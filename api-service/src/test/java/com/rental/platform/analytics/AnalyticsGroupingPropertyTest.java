package com.rental.platform.analytics;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Property 24 的属性测试：统计分组之和等于总计（任务 16.2）。
 *
 * <p>Feature: house-rental-platform, Property 24: 统计分组之和等于总计——对任意业务数据，任一维度下各分组指标
 * 之和等于该指标的总计值（成交量精确相等；成交金额/佣金累计舍入误差 ≤0.01）。</p>
 *
 * <p><b>Validates: Requirements 15.1, 15.4, 15.6</b></p>
 *
 * <h2>测试策略</h2>
 * <p>被测对象为纯聚合 {@link AnalyticsAggregator}。生成任意成交事实集合，分别按时间/区域/经纪人维度聚合，
 * 断言：各分组成交量之和 == 总成交量；各分组成交金额之和 == 总成交金额（误差 ≤0.01）；佣金同理。
 * 由于先逐条精确累加再统一规整，理论误差为 0，但断言以 ≤0.01 容差表述以符合需求 15.6。</p>
 */
// Feature: house-rental-platform, Property 24: 统计分组之和等于总计
class AnalyticsGroupingPropertyTest {

    @Property(tries = 400)
    void groupSums_equalTotals_acrossAllDimensions(@ForAll("facts") List<DealFact> facts) {
        assertConsistency(AnalyticsAggregator.byTime(facts, TimeGranularity.DAY));
        assertConsistency(AnalyticsAggregator.byTime(facts, TimeGranularity.WEEK));
        assertConsistency(AnalyticsAggregator.byTime(facts, TimeGranularity.MONTH));
        assertConsistency(AnalyticsAggregator.byRegion(facts));
        assertConsistency(AnalyticsAggregator.byAgent(facts));
    }

    /** 区域维度结果须按成交金额降序（需求 15.3）。 */
    @Property(tries = 200)
    void regionRows_sortedByAmountDescending(@ForAll("facts") List<DealFact> facts) {
        List<StatRow> rows = AnalyticsAggregator.byRegion(facts).rows();
        for (int i = 1; i < rows.size(); i++) {
            assertThat(rows.get(i - 1).dealAmount())
                    .as("区域维度须按成交金额降序")
                    .isGreaterThanOrEqualTo(rows.get(i).dealAmount());
        }
    }

    private void assertConsistency(StatResult result) {
        long sumCount = 0;
        BigDecimal sumAmount = BigDecimal.ZERO;
        BigDecimal sumCommission = BigDecimal.ZERO;
        for (StatRow row : result.rows()) {
            sumCount += row.dealCount();
            sumAmount = sumAmount.add(row.dealAmount());
            sumCommission = sumCommission.add(row.commission());
        }
        assertThat(sumCount).as("各分组成交量之和=总成交量").isEqualTo(result.totalDealCount());
        assertThat(sumAmount.subtract(result.totalDealAmount()).abs())
                .as("各分组成交金额之和与总计误差≤0.01")
                .isLessThanOrEqualTo(new BigDecimal("0.01"));
        assertThat(sumCommission.subtract(result.totalCommission()).abs())
                .as("各分组佣金之和与总计误差≤0.01")
                .isLessThanOrEqualTo(new BigDecimal("0.01"));
    }

    @Provide
    Arbitrary<List<DealFact>> facts() {
        Arbitrary<LocalDate> date = Arbitraries.integers().between(0, 400)
                .map(d -> LocalDate.of(2025, 1, 1).plusDays(d));
        Arbitrary<String> region = Arbitraries.of("朝阳", "海淀", "西城", "东城");
        Arbitrary<Long> agentId = Arbitraries.longs().between(1L, 5L);
        Arbitrary<BigDecimal> amount = Arbitraries.bigDecimals()
                .between(new BigDecimal("0.01"), new BigDecimal("99999.99")).ofScale(2);
        Arbitrary<BigDecimal> commission = Arbitraries.bigDecimals()
                .between(new BigDecimal("0.01"), new BigDecimal("9999.99")).ofScale(2);

        Arbitrary<DealFact> fact = Combinators.combine(date, region, agentId, amount, commission)
                .as((d, r, a, amt, comm) -> new DealFact(d, r, a, amt, comm, 1L));
        return fact.list().ofMinSize(0).ofMaxSize(80);
    }
}
