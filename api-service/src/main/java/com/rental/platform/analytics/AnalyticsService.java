package com.rental.platform.analytics;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rental.platform.common.exception.BusinessException;
import com.rental.platform.common.exception.ErrorCode;
import com.rental.platform.common.exception.ValidationException;
import com.rental.platform.commission.entity.Commission;
import com.rental.platform.commission.mapper.CommissionMapper;
import com.rental.platform.listing.entity.Listing;
import com.rental.platform.listing.mapper.ListingMapper;
import com.rental.platform.order.OrderStatus;
import com.rental.platform.order.entity.RentalOrder;
import com.rental.platform.order.mapper.RentalOrderMapper;

/**
 * 多维度数据统计服务（AnalyticsService，需求 15）。
 *
 * <p>按时间/区域/经纪人维度对已完成成交进行聚合统计，并支持导出。统计聚合逻辑下沉到纯引擎
 * {@link AnalyticsAggregator}（已被 Property 24 覆盖），本服务负责区间校验、事实加载与导出上限控制：</p>
 * <ul>
 *   <li><b>区间校验</b>（需求 15.2）：未指定起止、起始晚于结束、跨度 >366 天一律拒绝，不返回数据。</li>
 *   <li><b>事实加载</b>：以"已完成"租赁订单为成交事实，关联其佣金与房源区域。</li>
 *   <li><b>空区间</b>（需求 15.5）：返回空结果集且合计为 0。</li>
 *   <li><b>导出</b>（需求 15.7/15.8）：导出行集合与查询结果完全一致；超过 1,000,000 行终止不生成部分文件。</li>
 * </ul>
 */
@Service
public class AnalyticsService {

    /** 统计区间最大跨度：366 天（需求 15.2）。 */
    public static final long MAX_RANGE_DAYS = 366L;

    /** 单文件导出行数上限：1,000,000（需求 15.7/15.8）。 */
    public static final int EXPORT_MAX_ROWS = 1_000_000;

    private final RentalOrderMapper rentalOrderMapper;
    private final CommissionMapper commissionMapper;
    private final ListingMapper listingMapper;

    public AnalyticsService(RentalOrderMapper rentalOrderMapper,
                            CommissionMapper commissionMapper,
                            ListingMapper listingMapper) {
        this.rentalOrderMapper = Objects.requireNonNull(rentalOrderMapper, "rentalOrderMapper 不能为空");
        this.commissionMapper = Objects.requireNonNull(commissionMapper, "commissionMapper 不能为空");
        this.listingMapper = Objects.requireNonNull(listingMapper, "listingMapper 不能为空");
    }

    // ------------------------------------------------------------------
    // 时间维度（需求 15.1/15.2）
    // ------------------------------------------------------------------

    /**
     * 时间维度统计（日/周/月，需求 15.1）。
     *
     * @param start       区间起（含）
     * @param end         区间止（含）
     * @param granularity 时间粒度
     * @return 统计结果
     */
    public StatResult byTime(LocalDate start, LocalDate end, TimeGranularity granularity) {
        validateRange(start, end);
        return AnalyticsAggregator.byTime(loadFacts(start, end), granularity);
    }

    // ------------------------------------------------------------------
    // 区域维度（需求 15.3）
    // ------------------------------------------------------------------

    /**
     * 区域维度统计（按成交金额降序，需求 15.3）。
     *
     * @param start 区间起（含）
     * @param end   区间止（含）
     * @return 统计结果
     */
    public StatResult byRegion(LocalDate start, LocalDate end) {
        validateRange(start, end);
        return AnalyticsAggregator.byRegion(loadFacts(start, end));
    }

    // ------------------------------------------------------------------
    // 经纪人维度（需求 15.4）
    // ------------------------------------------------------------------

    /**
     * 经纪人维度统计（带看/成交/佣金，需求 15.4）。
     *
     * @param start 区间起（含）
     * @param end   区间止（含）
     * @return 统计结果
     */
    public StatResult byAgent(LocalDate start, LocalDate end) {
        validateRange(start, end);
        return AnalyticsAggregator.byAgent(loadFacts(start, end));
    }

    // ------------------------------------------------------------------
    // 导出（需求 15.7/15.8）
    // ------------------------------------------------------------------

    /**
     * 导出统计结果行（与查询结果完全一致，需求 15.7）；超过 1,000,000 行终止不生成部分文件（需求 15.8）。
     *
     * @param result 待导出的统计结果
     * @return 导出行集合（与 {@code result.rows()} 完全一致）
     */
    public List<StatRow> export(StatResult result) {
        if (result.rows().size() > EXPORT_MAX_ROWS) {
            // 需求 15.8：超限终止，不生成部分文件
            throw new BusinessException(ErrorCode.BUSINESS_PRECONDITION,
                    "导出行数超过上限 " + EXPORT_MAX_ROWS + "，已终止导出");
        }
        // 需求 15.7：导出内容与查询结果完全一致
        return new ArrayList<>(result.rows());
    }

    // ------------------------------------------------------------------
    // 内部辅助
    // ------------------------------------------------------------------

    /**
     * 加载区间内的成交事实：以"已完成"租赁订单为基础，关联佣金金额与房源区域。
     */
    private List<DealFact> loadFacts(LocalDate start, LocalDate end) {
        LocalDateTime startTime = start.atStartOfDay();
        LocalDateTime endTime = end.atTime(LocalTime.MAX);
        List<RentalOrder> orders = rentalOrderMapper.selectList(new LambdaQueryWrapper<RentalOrder>()
                .eq(RentalOrder::getStatus, OrderStatus.COMPLETED)
                .ge(RentalOrder::getDealTime, startTime)
                .le(RentalOrder::getDealTime, endTime));

        List<DealFact> facts = new ArrayList<>();
        for (RentalOrder order : orders) {
            BigDecimal commission = lookupCommission(order.getId());
            String region = lookupRegion(order.getListingId());
            LocalDate dealDate = order.getDealTime() == null
                    ? order.getCreatedAt().toLocalDate()
                    : order.getDealTime().toLocalDate();
            facts.add(new DealFact(dealDate, region, order.getAgentId(),
                    order.getAmount(), commission, 1L));
        }
        return facts;
    }

    private BigDecimal lookupCommission(Long orderId) {
        Commission c = commissionMapper.selectOne(
                new LambdaQueryWrapper<Commission>().eq(Commission::getOrderId, orderId));
        return c == null || c.getAmount() == null ? BigDecimal.ZERO : c.getAmount();
    }

    private String lookupRegion(Long listingId) {
        if (listingId == null) {
            return "未知";
        }
        Listing listing = listingMapper.selectById(listingId);
        if (listing == null || listing.getDistrict() == null) {
            return "未知";
        }
        return listing.getDistrict();
    }

    /**
     * 校验统计区间（需求 15.2）：未指定起止、起始晚于结束、跨度 >366 天一律拒绝。
     */
    private static void validateRange(LocalDate start, LocalDate end) {
        if (start == null || end == null) {
            throw new ValidationException("统计区间无效：必须同时指定起止日期");
        }
        if (start.isAfter(end)) {
            throw new ValidationException("统计区间无效：起始日期晚于结束日期");
        }
        // 跨度（含端点）= end - start + 1 天；>366 天拒绝
        long spanDays = java.time.temporal.ChronoUnit.DAYS.between(start, end) + 1;
        if (spanDays > MAX_RANGE_DAYS) {
            throw new ValidationException("统计区间无效：查询跨度不得超过 366 天");
        }
    }
}
