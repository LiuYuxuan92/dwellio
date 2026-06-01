package com.rental.platform.analytics;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import com.rental.platform.common.util.Money;

/**
 * 多维度统计聚合引擎（纯函数，需求 15，对应 Property 24）。
 *
 * <p>对统计事实集合 {@link DealFact} 按指定维度分组求和，并计算总计。本类不依赖数据库或 Spring 容器，
 * 可被属性测试（Property 24，任务 16.2）以随机事实集合直接驱动，断言"各分组之和=总计"。</p>
 *
 * <h2>核心不变量（需求 15.6）</h2>
 * <p>对任一维度：各分组行的成交量/成交金额/佣金之和分别等于结果的总计值。由于先对每条事实精确累加、
 * 最后统一规整为两位小数，累计舍入误差为 0（满足 ≤0.01 容差）。空集合返回空行与 0 总计（需求 15.5）。</p>
 */
public final class AnalyticsAggregator {

    private AnalyticsAggregator() {
        throw new AssertionError("工具类禁止实例化");
    }

    /**
     * 时间维度统计：按粒度分组（需求 15.1）。
     *
     * @param facts       事实集合
     * @param granularity 时间粒度
     * @return 统计结果（按分组键升序）
     */
    public static StatResult byTime(List<DealFact> facts, TimeGranularity granularity) {
        return aggregate(facts, f -> granularity.bucketKey(f.dealDate()), false, true);
    }

    /**
     * 区域维度统计：按区域分组，按成交金额降序（需求 15.3）。
     *
     * @param facts 事实集合
     * @return 统计结果（按成交金额降序）
     */
    public static StatResult byRegion(List<DealFact> facts) {
        return aggregate(facts, DealFact::region, true, false);
    }

    /**
     * 经纪人维度统计：按经纪人分组（需求 15.4，含带看数）。
     *
     * @param facts 事实集合
     * @return 统计结果（按分组键升序）
     */
    public static StatResult byAgent(List<DealFact> facts) {
        return aggregate(facts, f -> String.valueOf(f.agentId()), false, true);
    }

    /**
     * 通用分组聚合。
     *
     * @param facts          事实集合（{@code null} 视为空）
     * @param keyFn          分组键提取函数
     * @param sortByAmountDesc 是否按成交金额降序（区域维度），否则按分组键升序
     * @param keySortAsc     当不按金额排序时是否按键升序
     * @return 统计结果（各分组之和 == 总计）
     */
    private static StatResult aggregate(List<DealFact> facts, Function<DealFact, String> keyFn,
                                        boolean sortByAmountDesc, boolean keySortAsc) {
        Map<String, long[]> countAndViewings = new LinkedHashMap<>();
        Map<String, BigDecimal[]> amounts = new LinkedHashMap<>();
        BigDecimal totalAmount = BigDecimal.ZERO;
        BigDecimal totalCommission = BigDecimal.ZERO;
        long totalCount = 0;

        if (facts != null) {
            for (DealFact f : facts) {
                if (f == null) {
                    continue;
                }
                String key = keyFn.apply(f);
                if (key == null) {
                    key = "";
                }
                BigDecimal dealAmount = f.dealAmount() == null ? BigDecimal.ZERO : f.dealAmount();
                BigDecimal commission = f.commission() == null ? BigDecimal.ZERO : f.commission();

                long[] cv = countAndViewings.computeIfAbsent(key, k -> new long[2]);
                cv[0] += 1;            // 成交量
                cv[1] += f.viewings(); // 带看数
                BigDecimal[] amt = amounts.computeIfAbsent(key,
                        k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
                amt[0] = amt[0].add(dealAmount);
                amt[1] = amt[1].add(commission);

                totalCount += 1;
                totalAmount = totalAmount.add(dealAmount);
                totalCommission = totalCommission.add(commission);
            }
        }

        List<StatRow> rows = new ArrayList<>();
        for (Map.Entry<String, long[]> e : countAndViewings.entrySet()) {
            String key = e.getKey();
            long[] cv = e.getValue();
            BigDecimal[] amt = amounts.get(key);
            rows.add(new StatRow(key, cv[0], Money.round(amt[0]), Money.round(amt[1]), cv[1]));
        }

        if (sortByAmountDesc) {
            rows.sort(Comparator.comparing(StatRow::dealAmount).reversed()
                    .thenComparing(StatRow::groupKey));
        } else if (keySortAsc) {
            rows.sort(Comparator.comparing(StatRow::groupKey));
        }

        return new StatResult(rows, totalCount, Money.round(totalAmount), Money.round(totalCommission));
    }
}
