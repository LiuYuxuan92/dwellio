package com.rental.platform.commission;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rental.platform.common.exception.BusinessException;
import com.rental.platform.common.exception.ErrorCode;
import com.rental.platform.common.exception.ResourceNotFoundException;
import com.rental.platform.common.exception.ValidationException;
import com.rental.platform.common.util.Money;
import com.rental.platform.commission.entity.Commission;
import com.rental.platform.commission.entity.SettlementSheet;
import com.rental.platform.commission.mapper.CommissionMapper;
import com.rental.platform.commission.mapper.SettlementSheetMapper;
import com.rental.platform.ledger.LedgerService;
import com.rental.platform.ledger.entity.LedgerEntry;

/**
 * 佣金服务（CommissionService，需求 8/16/22）。
 *
 * <p>承载佣金计算、状态机流转、明细/汇总查询、按周期生成结算单、确认发放（含触发记账与原子回滚）：</p>
 * <ul>
 *   <li><b>计算</b>（需求 8.4/8.5/22.1）：订单完成时按成交金额 × 佣金比例（0–100%，HALF_UP 到 0.01）生成
 *       "待结算"佣金；成交金额或费率缺失不生成佣金并返回错误。一笔订单至多一条佣金（order_id 唯一）。</li>
 *   <li><b>状态机</b>（需求 22.6/22.7）：经 {@link CommissionStateMachine} 守卫单向流转；订单退款/取消 → 已冲销。</li>
 *   <li><b>结算单生成</b>（需求 16.1/16.2/16.5/22.2）：按周期汇总"待结算"佣金按经纪人生成结算单——每个有
 *       待结算佣金的经纪人恰好一张、金额 = 明细之和、佣金被打上唯一 settlementId（不可纳入多单）。</li>
 *   <li><b>发放</b>（需求 16.3/16.4/22.3/22.4/22.5）：单一事务内佣金批量 待结算→已结算、结算单→已发放、
 *       触发 LedgerService 记账；记账失败整体回滚（事务），无佣金被置"已结算"。</li>
 * </ul>
 */
@Service
public class CommissionService {

    /** 总账来源类型：佣金结算发放。 */
    public static final String LEDGER_SOURCE_COMMISSION = "COMMISSION";

    private final CommissionMapper commissionMapper;
    private final SettlementSheetMapper settlementSheetMapper;
    private final LedgerService ledgerService;

    public CommissionService(CommissionMapper commissionMapper,
                             SettlementSheetMapper settlementSheetMapper,
                             LedgerService ledgerService) {
        this.commissionMapper = Objects.requireNonNull(commissionMapper, "commissionMapper 不能为空");
        this.settlementSheetMapper = Objects.requireNonNull(settlementSheetMapper, "settlementSheetMapper 不能为空");
        this.ledgerService = Objects.requireNonNull(ledgerService, "ledgerService 不能为空");
    }

    // ------------------------------------------------------------------
    // 计算（需求 8.4/8.5/22.1）
    // ------------------------------------------------------------------

    /**
     * 订单完成计佣：成交金额 × 佣金比例（0–1，HALF_UP 到 0.01）→ "待结算"（需求 8.4/8.5/22.1）。
     *
     * <p>成交金额或费率缺失/非法 → 抛错不生成佣金。一笔订单至多一条佣金（order_id 唯一），重复触发
     * 由 DB 唯一约束兜底，返回既有佣金（幂等）。</p>
     *
     * @param orderId    来源订单 ID
     * @param agentId    归属经纪人 ID
     * @param baseAmount 成交金额（计算基数）
     * @param rate       佣金比例（0–1）
     * @return 生成（或既有）的佣金
     */
    @Transactional
    public Commission calculateOnOrderCompleted(Long orderId, Long agentId,
                                                BigDecimal baseAmount, BigDecimal rate) {
        if (orderId == null || agentId == null) {
            throw new ValidationException("计佣的订单/经纪人标识不能为空");
        }
        if (baseAmount == null) {
            throw new ValidationException("成交金额缺失，无法计佣");
        }
        if (!Money.isValidRate(rate)) {
            throw new ValidationException("佣金比例缺失或非法（须落在 0–1）");
        }

        Commission existing = commissionMapper.selectOne(
                new LambdaQueryWrapper<Commission>().eq(Commission::getOrderId, orderId));
        if (existing != null) {
            return existing;
        }

        Commission commission = new Commission();
        commission.setOrderId(orderId);
        commission.setAgentId(agentId);
        commission.setBaseAmount(Money.round(baseAmount));
        commission.setRate(rate);
        commission.setAmount(Money.calcByRate(baseAmount, rate));
        commission.setStatus(CommissionStatus.PENDING_SETTLE);
        LocalDateTime now = LocalDateTime.now();
        commission.setCreatedAt(now);
        commission.setUpdatedAt(now);
        try {
            commissionMapper.insert(commission);
        } catch (DuplicateKeyException e) {
            Commission concurrent = commissionMapper.selectOne(
                    new LambdaQueryWrapper<Commission>().eq(Commission::getOrderId, orderId));
            if (concurrent != null) {
                return concurrent;
            }
            throw e;
        }
        return commission;
    }

    // ------------------------------------------------------------------
    // 冲销（需求 22.6）
    // ------------------------------------------------------------------

    /**
     * 订单退款/取消 → 将其佣金置"已冲销"（需求 22.6），经状态机守卫（待结算/已结算 → 已冲销）。
     *
     * @param orderId 订单 ID
     */
    @Transactional
    public void reverseByOrder(Long orderId) {
        Commission commission = commissionMapper.selectOne(
                new LambdaQueryWrapper<Commission>().eq(Commission::getOrderId, orderId));
        if (commission == null) {
            return; // 无佣金则无需冲销
        }
        CommissionStateMachine.requireTransit(commission.getStatus(), CommissionStatus.REVERSED);
        commission.setStatus(CommissionStatus.REVERSED);
        commission.setUpdatedAt(LocalDateTime.now());
        commissionMapper.updateById(commission);
    }

    // ------------------------------------------------------------------
    // 查询（需求 8.6/8.7）
    // ------------------------------------------------------------------

    /**
     * 经纪人佣金明细（金额/来源订单/结算状态，需求 8.6）。
     *
     * @param agentId 经纪人 ID
     * @return 该经纪人全部佣金，按创建时间倒序
     */
    public List<Commission> listByAgent(Long agentId) {
        return commissionMapper.selectList(new LambdaQueryWrapper<Commission>()
                .eq(Commission::getAgentId, agentId)
                .orderByDesc(Commission::getCreatedAt)
                .orderByDesc(Commission::getId));
    }

    /**
     * 经纪人佣金汇总：周期内待结算总额 + 累计已结算总额（需求 8.7）。
     *
     * @param agentId 经纪人 ID
     * @return 汇总（pendingTotal + settledTotal）
     */
    public CommissionSummary summary(Long agentId) {
        List<Commission> all = commissionMapper.selectList(
                new LambdaQueryWrapper<Commission>().eq(Commission::getAgentId, agentId));
        BigDecimal pending = BigDecimal.ZERO;
        BigDecimal settled = BigDecimal.ZERO;
        for (Commission c : all) {
            if (CommissionStatus.PENDING_SETTLE.equals(c.getStatus())) {
                pending = pending.add(c.getAmount());
            } else if (CommissionStatus.SETTLED.equals(c.getStatus())) {
                settled = settled.add(c.getAmount());
            }
        }
        return new CommissionSummary(Money.round(pending), Money.round(settled));
    }

    // ------------------------------------------------------------------
    // 结算单生成（需求 16.1/16.2/16.5/22.2）
    // ------------------------------------------------------------------

    /**
     * 按周期汇总"待结算"佣金，按经纪人各生成一张结算单（需求 16.1/16.2/16.5/22.2）。
     *
     * <p>每个有待结算佣金的经纪人恰好生成一张结算单；金额 = 该经纪人待结算佣金之和；每笔佣金被打上唯一
     * {@code settlementId}（一笔佣金不可纳入多张结算单）。周期内无待结算佣金不建单。</p>
     *
     * @param period 结算周期（如 2024-01）
     * @return 本次生成的结算单列表（每个经纪人一张）
     */
    @Transactional
    public List<SettlementSheet> generateSettlements(String period) {
        if (period == null || period.isBlank()) {
            throw new ValidationException("结算周期不能为空");
        }
        // 仅纳入"待结算"且尚未归属任何结算单的佣金
        List<Commission> pending = commissionMapper.selectList(
                new LambdaQueryWrapper<Commission>()
                        .eq(Commission::getStatus, CommissionStatus.PENDING_SETTLE)
                        .isNull(Commission::getSettlementId));

        // 按经纪人分组（保持稳定顺序）
        Map<Long, List<Commission>> byAgent = new LinkedHashMap<>();
        for (Commission c : pending) {
            byAgent.computeIfAbsent(c.getAgentId(), k -> new ArrayList<>()).add(c);
        }

        List<SettlementSheet> sheets = new ArrayList<>();
        for (Map.Entry<Long, List<Commission>> entry : byAgent.entrySet()) {
            Long agentId = entry.getKey();
            List<Commission> items = entry.getValue();
            BigDecimal total = BigDecimal.ZERO;
            for (Commission c : items) {
                total = total.add(c.getAmount());
            }
            SettlementSheet sheet = new SettlementSheet();
            sheet.setAgentId(agentId);
            sheet.setPeriod(period);
            sheet.setTotalAmount(Money.round(total));
            sheet.setStatus(SettlementSheet.STATUS_PENDING_PAYOUT);
            sheet.setCreatedAt(LocalDateTime.now());
            settlementSheetMapper.insert(sheet);

            // 将本经纪人待结算佣金绑定到该结算单（唯一归属，需求 16.5）
            for (Commission c : items) {
                c.setSettlementId(sheet.getId());
                c.setUpdatedAt(LocalDateTime.now());
                commissionMapper.updateById(c);
            }
            sheets.add(sheet);
        }
        return sheets;
    }

    // ------------------------------------------------------------------
    // 发放（需求 16.3/16.4/22.3/22.4/22.5/22.8）
    // ------------------------------------------------------------------

    /**
     * 确认发放结算单：单一事务内佣金批量 待结算→已结算、结算单→已发放、触发记账（需求 16.3/16.4/22.4/22.5）。
     *
     * <p>记账失败抛异常 → 事务整体回滚至发放前状态，无佣金被置"已结算"（需求 16.4/22.5）。记账金额等于
     * 结算单应结金额（EXPENSE 方向），来源为 {@code (COMMISSION, settlementId)}（幂等，对账可依据该分录核对）。</p>
     *
     * @param settlementId 结算单 ID
     * @return 已发放的结算单
     */
    @Transactional
    public SettlementSheet payout(Long settlementId) {
        SettlementSheet sheet = settlementSheetMapper.selectById(settlementId);
        if (sheet == null) {
            throw new ResourceNotFoundException("结算单不存在");
        }
        if (!SettlementSheet.STATUS_PENDING_PAYOUT.equals(sheet.getStatus())) {
            throw new BusinessException(ErrorCode.BUSINESS_PRECONDITION, "结算单非待发放状态，不可发放");
        }

        List<Commission> items = commissionMapper.selectList(
                new LambdaQueryWrapper<Commission>().eq(Commission::getSettlementId, settlementId));
        // 佣金批量 待结算→已结算（经状态机守卫）
        for (Commission c : items) {
            CommissionStateMachine.requireTransit(c.getStatus(), CommissionStatus.SETTLED);
            c.setStatus(CommissionStatus.SETTLED);
            c.setUpdatedAt(LocalDateTime.now());
            commissionMapper.updateById(c);
        }
        // 结算单 → 已发放
        sheet.setStatus(SettlementSheet.STATUS_PAID_OUT);
        sheet.setPaidAt(LocalDateTime.now());
        settlementSheetMapper.updateById(sheet);

        // 触发记账（支出）；失败抛异常 → 整个事务回滚（需求 16.4/22.5）
        ledgerService.record(LEDGER_SOURCE_COMMISSION, sheet.getId(),
                sheet.getTotalAmount(), LedgerEntry.DIRECTION_EXPENSE);
        return sheet;
    }

    /**
     * 结算单列表（需求 16.7）。
     *
     * @param status 状态筛选（{@code null} 不筛选）
     * @return 结算单列表，按创建时间倒序
     */
    public List<SettlementSheet> listSettlements(String status) {
        return settlementSheetMapper.selectList(new LambdaQueryWrapper<SettlementSheet>()
                .eq(status != null, SettlementSheet::getStatus, status)
                .orderByDesc(SettlementSheet::getCreatedAt)
                .orderByDesc(SettlementSheet::getId));
    }

    /** 经纪人佣金汇总值对象（需求 8.7）。 */
    public record CommissionSummary(BigDecimal pendingTotal, BigDecimal settledTotal) {
    }
}
