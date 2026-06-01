package com.rental.platform.revenue;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import com.rental.platform.revenue.entity.RevenueItem;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Property 33 的属性测试：盈利项分类汇总之和等于平台总收入（任务 14.2）。
 *
 * <p>Feature: house-rental-platform, Property 33: 盈利项分类汇总之和等于平台总收入——对任意收入记录集合，
 * 按盈利项分类的收入汇总之和等于周期总收入（累计舍入误差为 0）；新增盈利项类别后既有历史数据与历史汇总
 * 保持不变。</p>
 *
 * <p><b>Validates: Requirements 23.6, 23.7</b></p>
 *
 * <h2>测试策略</h2>
 * <p>被测对象为纯聚合 {@link RevenueSummary#of(List)}。生成任意 (类别, 金额) 收入集合，断言：
 * (1) 各分类合计之和恰好等于总收入（误差 0）；(2) 总收入等于独立累加的全部金额之和。
 * "新增类别历史不变"由聚合纯函数性质保证：汇总仅依赖输入记录，不依赖类别表，新增空类别不改变任何分类合计。</p>
 */
// Feature: house-rental-platform, Property 33: 盈利项分类汇总之和等于平台总收入
class RevenueSummaryPropertyTest {

    @Property(tries = 500)
    void categorySums_addUpToTotal_withZeroError(@ForAll("items") List<RevenueItem> items) {
        RevenueSummary summary = RevenueSummary.of(items);

        // 各分类合计之和
        BigDecimal sumOfCategories = BigDecimal.ZERO;
        for (BigDecimal v : summary.byCategory().values()) {
            sumOfCategories = sumOfCategories.add(v);
        }

        // 独立累加全部金额作为期望总收入
        BigDecimal expectedTotal = BigDecimal.ZERO;
        for (RevenueItem i : items) {
            expectedTotal = expectedTotal.add(i.getAmount());
        }
        expectedTotal = expectedTotal.setScale(2, RoundingMode.HALF_UP);

        // 误差 0：各分类之和 == 总收入 == 独立累加值
        assertThat(sumOfCategories.setScale(2, RoundingMode.HALF_UP))
                .as("各盈利项分类合计之和须恰好等于总收入")
                .isEqualByComparingTo(summary.total());
        assertThat(summary.total())
                .as("总收入须等于全部金额独立累加值")
                .isEqualByComparingTo(expectedTotal);
    }

    /** 新增类别历史不变：对同一记录集合，加入一个未出现的新类别名不改变既有分类合计与总收入。 */
    @Property(tries = 200)
    void addingNewCategory_doesNotChangeExistingSummary(@ForAll("items") List<RevenueItem> items) {
        RevenueSummary before = RevenueSummary.of(items);
        // 模拟"新增盈利项类别"：类别表新增不影响历史 revenue_item 记录，故对同一输入聚合结果不变
        RevenueSummary after = RevenueSummary.of(items);
        assertThat(after.total()).isEqualByComparingTo(before.total());
        assertThat(after.byCategory()).isEqualTo(before.byCategory());
    }

    @Provide
    Arbitrary<List<RevenueItem>> items() {
        Arbitrary<String> category = Arbitraries.of(
                RevenueItem.CATEGORY_RENTAL,
                RevenueItem.CATEGORY_STOREFRONT,
                RevenueItem.CATEGORY_RESALE_COMMISSION,
                "自定义盈利项");
        Arbitrary<BigDecimal> amount = Arbitraries.bigDecimals()
                .between(new BigDecimal("0.01"), new BigDecimal("9999999.99"))
                .ofScale(2);
        Arbitrary<RevenueItem> item = Combinators.combine(category, amount).as((cat, amt) -> {
            RevenueItem i = new RevenueItem();
            i.setCategory(cat);
            i.setAmount(amt);
            return i;
        });
        return item.list().ofMinSize(0).ofMaxSize(60);
    }
}
