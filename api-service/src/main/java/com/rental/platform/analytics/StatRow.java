package com.rental.platform.analytics;

import java.math.BigDecimal;

/**
 * 统计结果行（一个分组的聚合度量，纯值对象）。
 *
 * <p>用于时间/区域/经纪人各维度的分组结果，也用于导出（需求 15.7：导出内容与查询结果完全一致）。</p>
 *
 * @param groupKey    分组键（时间桶 / 区域名 / 经纪人标识的字符串表示）
 * @param dealCount   成交量
 * @param dealAmount  成交金额合计（保留两位小数）
 * @param commission  佣金合计（保留两位小数）
 * @param viewings    带看数合计（经纪人维度有效）
 */
public record StatRow(
        String groupKey,
        long dealCount,
        BigDecimal dealAmount,
        BigDecimal commission,
        long viewings) {
}
