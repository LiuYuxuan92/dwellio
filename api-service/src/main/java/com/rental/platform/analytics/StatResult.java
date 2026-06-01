package com.rental.platform.analytics;

import java.math.BigDecimal;
import java.util.List;

/**
 * 统计结果（分组行 + 总计，纯值对象）。
 *
 * <p>核心不变量（Property 24，需求 15.6）：各分组行的度量之和等于总计（累计舍入误差 ≤0.01）。
 * 空区间时 {@code rows} 为空且各总计为 0（需求 15.5）。</p>
 *
 * @param rows            分组结果行
 * @param totalDealCount  成交量总计
 * @param totalDealAmount 成交金额总计
 * @param totalCommission 佣金总计
 */
public record StatResult(
        List<StatRow> rows,
        long totalDealCount,
        BigDecimal totalDealAmount,
        BigDecimal totalCommission) {
}
