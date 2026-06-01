package com.rental.platform.revenue;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rental.platform.common.exception.ValidationException;
import com.rental.platform.common.util.Money;
import com.rental.platform.revenue.entity.RevenueCategory;
import com.rental.platform.revenue.entity.RevenueItem;
import com.rental.platform.revenue.mapper.RevenueCategoryMapper;
import com.rental.platform.revenue.mapper.RevenueItemMapper;

/**
 * 收益核算服务（RevenueService，需求 23）。
 *
 * <p>记录平台各盈利项收入并按盈利项分类汇总：</p>
 * <ul>
 *   <li><b>房租收入</b>（需求 23.2/23.3）：成交金额 × 平台分成比例（0–1，HALF_UP）；缺平台分成比例或
 *       成交金额则拒绝并返回缺失项。</li>
 *   <li><b>二手交易佣金</b>（需求 23.4）、<b>店面收入</b>（需求 23.5，含来源门店标识）。</li>
 *   <li><b>分类汇总</b>（需求 23.6）：各盈利项之和恰好等于周期总收入（误差 0），委托纯函数
 *       {@link RevenueSummary#of(List)}。</li>
 *   <li><b>新增盈利项类别</b>（需求 23.7）：新增类别不影响既有历史数据与历史汇总。</li>
 * </ul>
 */
@Service
public class RevenueService {

    private final RevenueItemMapper revenueItemMapper;
    private final RevenueCategoryMapper revenueCategoryMapper;

    public RevenueService(RevenueItemMapper revenueItemMapper,
                          RevenueCategoryMapper revenueCategoryMapper) {
        this.revenueItemMapper = Objects.requireNonNull(revenueItemMapper, "revenueItemMapper 不能为空");
        this.revenueCategoryMapper = Objects.requireNonNull(revenueCategoryMapper, "revenueCategoryMapper 不能为空");
    }

    // ------------------------------------------------------------------
    // 记房租收入（需求 23.2/23.3）
    // ------------------------------------------------------------------

    /**
     * 记录房租收入：成交金额 × 平台分成比例（0–1，HALF_UP 到 0.01，需求 23.2/23.3）。
     *
     * <p>缺平台分成比例或成交金额则拒绝并返回缺失项（{@link ValidationException}），不记录。</p>
     *
     * @param orderId       来源订单 ID
     * @param dealAmount    成交金额
     * @param platformRate  平台分成比例（0–1）
     * @return 记录的收入项
     */
    @Transactional
    public RevenueItem recordRentalIncome(Long orderId, BigDecimal dealAmount, BigDecimal platformRate) {
        if (dealAmount == null) {
            throw new ValidationException("缺少成交金额，无法记房租收入");
        }
        if (!Money.isValidRate(platformRate)) {
            throw new ValidationException("缺少或非法的平台分成比例（须落在 0–1）");
        }
        BigDecimal amount = Money.calcByRate(dealAmount, platformRate);
        return insertItem(RevenueItem.CATEGORY_RENTAL, orderId, amount, null);
    }

    // ------------------------------------------------------------------
    // 记二手交易佣金（需求 23.4）
    // ------------------------------------------------------------------

    /**
     * 记录二手交易佣金收入（需求 23.4）。
     *
     * @param resaleOrderId 二手交易订单 ID
     * @param amount        平台留存佣金金额
     * @return 记录的收入项
     */
    @Transactional
    public RevenueItem recordResaleCommission(Long resaleOrderId, BigDecimal amount) {
        if (!Money.isLargeAmount(amount)) {
            throw new ValidationException("二手交易佣金金额无效");
        }
        return insertItem(RevenueItem.CATEGORY_RESALE_COMMISSION, resaleOrderId, amount, null);
    }

    // ------------------------------------------------------------------
    // 记店面收入（需求 23.5）
    // ------------------------------------------------------------------

    /**
     * 记录店面收入，含来源门店标识（需求 23.5）。
     *
     * @param storeId 来源门店标识
     * @param amount  店面收入金额
     * @return 记录的收入项
     */
    @Transactional
    public RevenueItem recordStorefrontIncome(Long storeId, BigDecimal amount) {
        if (storeId == null) {
            throw new ValidationException("缺少来源门店标识");
        }
        if (!Money.isLargeAmount(amount)) {
            throw new ValidationException("店面收入金额无效");
        }
        return insertItem(RevenueItem.CATEGORY_STOREFRONT, null, amount, storeId);
    }

    // ------------------------------------------------------------------
    // 分类汇总（需求 23.6）
    // ------------------------------------------------------------------

    /**
     * 按盈利项分类汇总区间收入：各分类之和 == 周期总收入（误差 0，需求 23.6）。
     *
     * @param start 区间起（含，{@code null} 不限）
     * @param end   区间止（含，{@code null} 不限）
     * @return 分类汇总
     */
    public RevenueSummary summarize(LocalDateTime start, LocalDateTime end) {
        if (start != null && end != null && start.isAfter(end)) {
            throw new ValidationException("时间区间无效：起始时间晚于结束时间");
        }
        List<RevenueItem> items = revenueItemMapper.selectList(new LambdaQueryWrapper<RevenueItem>()
                .ge(start != null, RevenueItem::getOccurredAt, start)
                .le(end != null, RevenueItem::getOccurredAt, end));
        return RevenueSummary.of(items);
    }

    // ------------------------------------------------------------------
    // 新增盈利项类别（需求 23.7）
    // ------------------------------------------------------------------

    /**
     * 新增盈利项类别（需求 23.7）：不影响既有历史数据与历史汇总。
     *
     * @param name 类别名称（唯一）
     * @return 新建（或既有同名）的类别
     */
    @Transactional
    public RevenueCategory addCategory(String name) {
        if (name == null || name.isBlank()) {
            throw new ValidationException("盈利项类别名称不能为空");
        }
        RevenueCategory existing = revenueCategoryMapper.selectOne(
                new LambdaQueryWrapper<RevenueCategory>().eq(RevenueCategory::getName, name));
        if (existing != null) {
            return existing;
        }
        RevenueCategory category = new RevenueCategory();
        category.setName(name);
        category.setEnabled(true);
        category.setCreatedAt(LocalDateTime.now());
        try {
            revenueCategoryMapper.insert(category);
        } catch (DuplicateKeyException e) {
            RevenueCategory concurrent = revenueCategoryMapper.selectOne(
                    new LambdaQueryWrapper<RevenueCategory>().eq(RevenueCategory::getName, name));
            if (concurrent != null) {
                return concurrent;
            }
            throw e;
        }
        return category;
    }

    // ------------------------------------------------------------------
    // 内部辅助
    // ------------------------------------------------------------------

    private RevenueItem insertItem(String category, Long sourceId, BigDecimal amount, Long storeId) {
        RevenueItem item = new RevenueItem();
        item.setCategory(category);
        item.setSourceId(sourceId);
        item.setAmount(Money.round(amount));
        item.setStoreId(storeId);
        LocalDateTime now = LocalDateTime.now();
        item.setOccurredAt(now);
        item.setCreatedAt(now);
        revenueItemMapper.insert(item);
        return item;
    }
}
