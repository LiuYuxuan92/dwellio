package com.rental.platform.ledger;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.rental.platform.common.exception.BusinessException;
import com.rental.platform.common.exception.ErrorCode;
import com.rental.platform.common.exception.ResourceNotFoundException;
import com.rental.platform.common.exception.ValidationException;
import com.rental.platform.common.pagination.PageCaps;
import com.rental.platform.common.pagination.PageRequest;
import com.rental.platform.common.pagination.PageResult;
import com.rental.platform.common.util.Money;
import com.rental.platform.ledger.entity.LedgerEntry;
import com.rental.platform.ledger.mapper.LedgerEntryMapper;

/**
 * 总账服务（LedgerService，需求 14）。
 *
 * <p>提供自动记账、区间查询与冲正：</p>
 * <ul>
 *   <li><b>自动记账</b>（需求 14.1/14.2/14.4）：交易完成生成分录（金额/方向/来源/发生时间精确到秒），
 *       与来源单据一对一；以 {@code (sourceType, sourceId, entryKind)} 唯一约束 + 先查后写保证幂等——
 *       同一来源重复触发仅产生一条分录、重复触发返回已记账提示而非报错；分录写入后不可改、无物理删除。</li>
 *   <li><b>区间查询与合计</b>（需求 14.3/14.6/14.7）：按时间区间分页（≤100，时间升序）+ 收入/支出/净额；
 *       净额恒等于收入合计减支出合计；起始晚于结束拒绝；空区间返回空列表且合计为 0.00。</li>
 *   <li><b>冲正</b>（需求 14.5/14.8）：生成金额相反、关联原分录的冲正分录，不删不改原分录；
 *       已冲正分录或冲正分录本身不可再冲正。</li>
 * </ul>
 */
@Service
public class LedgerService {

    private final LedgerEntryMapper ledgerEntryMapper;

    public LedgerService(LedgerEntryMapper ledgerEntryMapper) {
        this.ledgerEntryMapper = Objects.requireNonNull(ledgerEntryMapper, "ledgerEntryMapper 不能为空");
    }

    // ------------------------------------------------------------------
    // 自动记账（需求 14.1/14.2/14.4）
    // ------------------------------------------------------------------

    /**
     * 幂等记账：为来源单据生成一条正常分录（需求 14.1/14.2/14.4）。
     *
     * <p>以 {@code (sourceType, sourceId, NORMAL)} 为幂等键先查后写：已存在则直接返回既有分录（幂等，
     * 不重复记账、不报错）；否则插入。并发下由 DB 唯一约束兜底，捕获 {@link DuplicateKeyException} 后
     * 返回既有分录。金额须落在大额域，方向须为 INCOME/EXPENSE，发生时间精确到秒。</p>
     *
     * @param sourceType 来源单据类型（PAYMENT/REFUND/COMMISSION/REVENUE...）
     * @param sourceId   来源单据标识
     * @param amount     金额（0.01-999,999,999.99）
     * @param direction  方向 INCOME/EXPENSE
     * @return 记账分录（新建或既有的幂等返回）
     */
    @Transactional
    public LedgerEntry record(String sourceType, Long sourceId, BigDecimal amount, String direction) {
        if (sourceType == null || sourceType.isBlank() || sourceId == null) {
            throw new ValidationException("记账来源标识不能为空");
        }
        if (!Money.isLargeAmount(amount)) {
            throw new ValidationException("记账金额无效");
        }
        if (!LedgerEntry.DIRECTION_INCOME.equals(direction)
                && !LedgerEntry.DIRECTION_EXPENSE.equals(direction)) {
            throw new ValidationException("记账方向无效：须为 INCOME 或 EXPENSE");
        }

        // 先查：同一来源单据已记账则幂等返回（需求 14.4）
        LedgerEntry existing = findNormalEntry(sourceType, sourceId);
        if (existing != null) {
            return existing;
        }

        LedgerEntry entry = new LedgerEntry();
        entry.setSourceType(sourceType);
        entry.setSourceId(sourceId);
        entry.setEntryKind(LedgerEntry.KIND_NORMAL);
        entry.setAmount(Money.round(amount));
        entry.setDirection(direction);
        entry.setOccurredAt(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
        entry.setReversed(false);
        entry.setCreatedAt(LocalDateTime.now());
        try {
            ledgerEntryMapper.insert(entry);
        } catch (DuplicateKeyException e) {
            // 并发兜底：唯一约束冲突 → 返回既有分录（幂等）
            LedgerEntry concurrent = findNormalEntry(sourceType, sourceId);
            if (concurrent != null) {
                return concurrent;
            }
            throw e;
        }
        return entry;
    }

    // ------------------------------------------------------------------
    // 区间查询与合计（需求 14.3/14.6/14.7）
    // ------------------------------------------------------------------

    /**
     * 按时间区间分页查询分录（每页 ≤100，发生时间升序，需求 14.6）。
     *
     * @param start   区间起（含）
     * @param end     区间止（含）
     * @param rawPage 页号
     * @param rawSize 每页条数（≤100）
     * @return 分录分页结果
     */
    public PageResult<LedgerEntry> query(LocalDateTime start, LocalDateTime end,
                                         Integer rawPage, Integer rawSize) {
        validateRange(start, end);
        PageRequest pageRequest = PageRequest.of(rawPage, rawSize, PageCaps.LEDGER_MAX);
        Page<LedgerEntry> page = Page.of(pageRequest.page(), pageRequest.size());
        IPage<LedgerEntry> result = ledgerEntryMapper.selectPage(page, rangeWrapper(start, end)
                .orderByAsc(LedgerEntry::getOccurredAt)
                .orderByAsc(LedgerEntry::getId));
        return PageResult.of(result.getRecords(), result.getTotal(), pageRequest);
    }

    /**
     * 按时间区间汇总收入/支出/净额（需求 14.3/14.7）。
     *
     * <p>净额恒等于收入合计减支出合计；空区间返回三者均为 0.00。聚合逻辑委托纯函数
     * {@link LedgerSummary#of(List)}。</p>
     *
     * @param start 区间起（含）
     * @param end   区间止（含）
     * @return 区间汇总
     */
    public LedgerSummary summarize(LocalDateTime start, LocalDateTime end) {
        validateRange(start, end);
        List<LedgerEntry> entries = ledgerEntryMapper.selectList(rangeWrapper(start, end));
        return LedgerSummary.of(entries);
    }

    // ------------------------------------------------------------------
    // 冲正（需求 14.5/14.8）
    // ------------------------------------------------------------------

    /**
     * 冲正一条分录：生成金额相反、方向相反、关联原分录的冲正分录，原分录不删不改（需求 14.5）。
     *
     * <p>约束（需求 14.8）：原分录若已被冲正则拒绝；冲正分录本身（{@code reversalOf != null}）不可再冲正。</p>
     *
     * @param entryId 待冲正的原分录 ID
     * @return 生成的冲正分录
     */
    @Transactional
    public LedgerEntry reverse(Long entryId) {
        LedgerEntry origin = requireEntry(entryId);
        // 需求 14.8：冲正分录本身不可再冲正
        if (origin.getReversalOf() != null) {
            throw new BusinessException(ErrorCode.BUSINESS_PRECONDITION, "冲正分录不可再冲正");
        }
        // 需求 14.8：已冲正分录不可再冲正
        if (Boolean.TRUE.equals(origin.getReversed())) {
            throw new BusinessException(ErrorCode.BUSINESS_PRECONDITION, "该分录已被冲正，不可重复冲正");
        }

        LedgerEntry reversal = new LedgerEntry();
        reversal.setSourceType(origin.getSourceType());
        reversal.setSourceId(origin.getSourceId());
        // 冲正分录用 REVERSAL 类型，避开 (sourceType, sourceId, NORMAL) 唯一约束
        reversal.setEntryKind(LedgerEntry.KIND_REVERSAL);
        // 金额相反：方向取反（收入↔支出），金额为原金额（方向表达正负）
        reversal.setAmount(origin.getAmount());
        reversal.setDirection(oppositeDirection(origin.getDirection()));
        reversal.setOccurredAt(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
        reversal.setReversed(false);
        reversal.setReversalOf(origin.getId());
        reversal.setCreatedAt(LocalDateTime.now());
        ledgerEntryMapper.insert(reversal);

        // 仅标记原分录"已被冲正"（不改其金额/方向/来源，满足不可篡改财务字段约束）
        origin.setReversed(true);
        ledgerEntryMapper.updateById(origin);
        return reversal;
    }

    // ------------------------------------------------------------------
    // 内部辅助
    // ------------------------------------------------------------------

    private LedgerEntry findNormalEntry(String sourceType, Long sourceId) {
        return ledgerEntryMapper.selectOne(new LambdaQueryWrapper<LedgerEntry>()
                .eq(LedgerEntry::getSourceType, sourceType)
                .eq(LedgerEntry::getSourceId, sourceId)
                .eq(LedgerEntry::getEntryKind, LedgerEntry.KIND_NORMAL));
    }

    private LedgerEntry requireEntry(Long entryId) {
        if (entryId == null) {
            throw new ResourceNotFoundException("分录不存在");
        }
        LedgerEntry entry = ledgerEntryMapper.selectById(entryId);
        if (entry == null) {
            throw new ResourceNotFoundException("分录不存在");
        }
        return entry;
    }

    private static String oppositeDirection(String direction) {
        return LedgerEntry.DIRECTION_INCOME.equals(direction)
                ? LedgerEntry.DIRECTION_EXPENSE
                : LedgerEntry.DIRECTION_INCOME;
    }

    private static LambdaQueryWrapper<LedgerEntry> rangeWrapper(LocalDateTime start, LocalDateTime end) {
        return new LambdaQueryWrapper<LedgerEntry>()
                .ge(start != null, LedgerEntry::getOccurredAt, start)
                .le(end != null, LedgerEntry::getOccurredAt, end);
    }

    private static void validateRange(LocalDateTime start, LocalDateTime end) {
        if (start != null && end != null && start.isAfter(end)) {
            throw new ValidationException("时间区间无效：起始时间晚于结束时间");
        }
    }
}
