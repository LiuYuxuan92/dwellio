package com.rental.platform.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import com.rental.platform.ledger.entity.LedgerEntry;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Property 22 的属性测试：净额等于收入合计减支出合计（任务 11.4）。
 *
 * <p>Feature: house-rental-platform, Property 22: 净额等于收入合计减支出合计——对任意分录集合，区间汇总返回的
 * 净额恒等于收入合计减支出合计。</p>
 *
 * <p><b>Validates: Requirements 14.3</b></p>
 *
 * <h2>测试策略</h2>
 * <p>被测对象为纯聚合 {@link LedgerSummary#of(List)}。生成任意 (方向, 金额) 分录集合，断言：
 * (1) 收入合计 = 全部 INCOME 金额之和；(2) 支出合计 = 全部 EXPENSE 金额之和；(3) 净额 = 收入 − 支出。
 * 期望值由测试内独立累加得出，与被测实现分别计算后比对。空集合断言三者均为 0.00（需求 14.7）。</p>
 */
// Feature: house-rental-platform, Property 22: 净额等于收入合计减支出合计
class LedgerNetIdentityPropertyTest {

    @Property(tries = 500)
    void net_equalsIncomeMinusExpense(@ForAll("entries") List<LedgerEntry> entries) {
        LedgerSummary summary = LedgerSummary.of(entries);

        // 独立累加期望值
        BigDecimal expectedIncome = BigDecimal.ZERO;
        BigDecimal expectedExpense = BigDecimal.ZERO;
        for (LedgerEntry e : entries) {
            if (LedgerEntry.DIRECTION_INCOME.equals(e.getDirection())) {
                expectedIncome = expectedIncome.add(e.getAmount());
            } else {
                expectedExpense = expectedExpense.add(e.getAmount());
            }
        }
        expectedIncome = expectedIncome.setScale(2, java.math.RoundingMode.HALF_UP);
        expectedExpense = expectedExpense.setScale(2, java.math.RoundingMode.HALF_UP);

        assertThat(summary.incomeTotal()).isEqualByComparingTo(expectedIncome);
        assertThat(summary.expenseTotal()).isEqualByComparingTo(expectedExpense);
        // 核心不变量：净额 = 收入 − 支出
        assertThat(summary.net())
                .isEqualByComparingTo(expectedIncome.subtract(expectedExpense));
    }

    @Property(tries = 1)
    void emptySet_allZero() {
        LedgerSummary summary = LedgerSummary.of(new ArrayList<>());
        assertThat(summary.incomeTotal()).isEqualByComparingTo("0.00");
        assertThat(summary.expenseTotal()).isEqualByComparingTo("0.00");
        assertThat(summary.net()).isEqualByComparingTo("0.00");
    }

    @Provide
    Arbitrary<List<LedgerEntry>> entries() {
        Arbitrary<String> direction = Arbitraries.of(
                LedgerEntry.DIRECTION_INCOME, LedgerEntry.DIRECTION_EXPENSE);
        Arbitrary<BigDecimal> amount = Arbitraries.bigDecimals()
                .between(new BigDecimal("0.01"), new BigDecimal("9999999.99"))
                .ofScale(2);
        Arbitrary<LedgerEntry> entry = Combinators.combine(direction, amount).as((d, a) -> {
            LedgerEntry e = new LedgerEntry();
            e.setDirection(d);
            e.setAmount(a);
            return e;
        });
        return entry.list().ofMinSize(0).ofMaxSize(50);
    }
}
