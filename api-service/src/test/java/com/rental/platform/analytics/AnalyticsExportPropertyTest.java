package com.rental.platform.analytics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.rental.platform.commission.mapper.CommissionMapper;
import com.rental.platform.listing.mapper.ListingMapper;
import com.rental.platform.order.mapper.RentalOrderMapper;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Property 25 的属性测试：导出内容与查询结果一致（任务 16.3）。
 *
 * <p>Feature: house-rental-platform, Property 25: 导出内容与查询结果一致——对任意 ≤1,000,000 行的统计结果，
 * 导出的行集合与当前查询条件下的统计结果完全一致（逐行、同序、同值）。</p>
 *
 * <p><b>Validates: Requirements 15.7</b></p>
 *
 * <h2>测试策略</h2>
 * <p>以 {@link AnalyticsService#export(StatResult)} 为 SUT（mapper 仅占位，不参与导出逻辑）。对任意聚合得到的
 * {@link StatResult}，断言导出行与 {@code result.rows()} 完全一致（顺序、内容逐行相等）。</p>
 */
// Feature: house-rental-platform, Property 25: 导出内容与查询结果一致
class AnalyticsExportPropertyTest {

    private final AnalyticsService service = new AnalyticsService(
            mock(RentalOrderMapper.class), mock(CommissionMapper.class), mock(ListingMapper.class));

    @Property(tries = 300)
    void export_matchesQueryResultExactly(@ForAll("facts") List<DealFact> facts,
                                          @ForAll("granularity") TimeGranularity granularity) {
        StatResult result = AnalyticsAggregator.byTime(facts, granularity);
        List<StatRow> exported = service.export(result);
        // 导出行与查询结果完全一致：同序、逐行相等
        assertThat(exported).containsExactlyElementsOf(result.rows());
    }

    @Property(tries = 100)
    void export_regionResult_matchesExactly(@ForAll("facts") List<DealFact> facts) {
        StatResult result = AnalyticsAggregator.byRegion(facts);
        assertThat(service.export(result)).containsExactlyElementsOf(result.rows());
    }

    @Provide
    Arbitrary<TimeGranularity> granularity() {
        return Arbitraries.of(TimeGranularity.DAY, TimeGranularity.WEEK, TimeGranularity.MONTH);
    }

    @Provide
    Arbitrary<List<DealFact>> facts() {
        Arbitrary<LocalDate> date = Arbitraries.integers().between(0, 200)
                .map(d -> LocalDate.of(2025, 1, 1).plusDays(d));
        Arbitrary<String> region = Arbitraries.of("朝阳", "海淀", "西城");
        Arbitrary<Long> agentId = Arbitraries.longs().between(1L, 4L);
        Arbitrary<BigDecimal> amount = Arbitraries.bigDecimals()
                .between(new BigDecimal("0.01"), new BigDecimal("99999.99")).ofScale(2);

        Arbitrary<DealFact> fact = Combinators.combine(date, region, agentId, amount)
                .as((d, r, a, amt) -> new DealFact(d, r, a, amt, new BigDecimal("10.00"), 1L));
        return fact.list().ofMinSize(0).ofMaxSize(50);
    }
}
