package com.rental.platform.analytics;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 统计事实记录（一笔成交的可聚合事实，纯值对象）。
 *
 * <p>作为多维度统计（时间/区域/经纪人，需求 15）的输入原子：每条记录刻画一笔成交在各维度上的取值与
 * 度量。统计聚合 {@link AnalyticsAggregator} 在此之上分组求和，保证"分组之和=总计"（Property 24）。</p>
 *
 * @param dealDate   成交日期（用于时间维度分组与区间过滤）
 * @param region     区域（用于区域维度分组）
 * @param agentId    经纪人 ID（用于经纪人维度分组）
 * @param dealAmount 成交金额
 * @param commission 佣金金额
 * @param viewings   带看数（经纪人维度统计用，通常单笔成交计 1 次或按实际带看数）
 */
public record DealFact(
        LocalDate dealDate,
        String region,
        Long agentId,
        BigDecimal dealAmount,
        BigDecimal commission,
        long viewings) {
}
