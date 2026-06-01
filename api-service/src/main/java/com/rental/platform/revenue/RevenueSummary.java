package com.rental.platform.revenue;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.rental.platform.common.util.Money;
import com.rental.platform.revenue.entity.RevenueItem;

/**
 * 盈利项分类汇总（纯计算值对象，需求 23.6，对应 Property 33）。
 *
 * <p>核心不变量：按盈利项分类的收入汇总之和<b>恰好等于</b>周期总收入（累计舍入误差为 0）。聚合逻辑抽取为
 * 纯静态方法 {@link #of(List)}，不依赖数据库，便于属性测试（Property 33，任务 14.2）以随机收入集合驱动。</p>
 *
 * @param byCategory 各盈利项类别 → 金额合计（保留两位小数）
 * @param total      周期总收入（= 各分类合计之和）
 */
public record RevenueSummary(Map<String, BigDecimal> byCategory, BigDecimal total) {

    /**
     * 由收入记录集合按类别聚合，并计算总收入（纯函数）。
     *
     * <p>总收入 = 全部记录金额之和；各分类合计之和恒等于总收入（误差 0）。空集合返回空分类映射与 0.00 总计。</p>
     *
     * @param items 收入记录集合（{@code null} 视为空）
     * @return 分类汇总（各分类之和 == 总收入）
     */
    public static RevenueSummary of(List<RevenueItem> items) {
        Map<String, BigDecimal> byCategory = new LinkedHashMap<>();
        BigDecimal total = BigDecimal.ZERO;
        if (items != null) {
            for (RevenueItem item : items) {
                if (item == null || item.getAmount() == null || item.getCategory() == null) {
                    continue;
                }
                byCategory.merge(item.getCategory(), item.getAmount(), BigDecimal::add);
                total = total.add(item.getAmount());
            }
        }
        // 规整各分类合计为两位小数
        Map<String, BigDecimal> rounded = new LinkedHashMap<>();
        for (Map.Entry<String, BigDecimal> e : byCategory.entrySet()) {
            rounded.put(e.getKey(), Money.round(e.getValue()));
        }
        return new RevenueSummary(rounded, Money.round(total));
    }
}
