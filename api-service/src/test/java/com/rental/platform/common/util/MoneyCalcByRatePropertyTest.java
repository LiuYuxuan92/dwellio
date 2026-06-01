package com.rental.platform.common.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.math.RoundingMode;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Example;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * {@link Money#calcByRate(BigDecimal, BigDecimal)} 的属性测试与边界示例测试。
 *
 * <p>对应设计文档正确性属性 <b>Property 31：佣金/收入计算正确（金额×比例）</b>，
 * 校验需求 22.1（佣金 = 成交金额 × 佣金比例，HALF_UP 到 0.01）、23.2（房租收入 = 成交金额 ×
 * 平台分成比例）、24.2（二手交易佣金 = 成交金额 × 佣金比例），三者均要求比例取值 0%–100%、
 * 结果四舍五入保留到 0.01 元。</p>
 *
 * <p><b>金额域成员断言策略说明：</b>设计属性声称结果应"落在 0.01–999,999,999.99 元的金额域内"，
 * 但 {@link Money#calcByRate(BigDecimal, BigDecimal)} 是一纯计算，不施加金额域约束：当比例为 0
 * （或比例过小导致四舍五入归零）时，结果为合法的 0.00，但低于域下限 0.01。为避免编写一条会因
 * 合理输入而失败的"伪属性"，本测试采取如下断言：</p>
 * <ul>
 *   <li>恒成立的边界：{@code 0.00 ≤ 结果 ≤ 999,999,999.99}（因金额 ∈ [0.01, MAX_LARGE]、比例 ∈ [0, 1]）；</li>
 *   <li>条件域成员：仅当 {@code 结果 ≥ 0.01} 时断言其落在大额域 [0.01, 999,999,999.99]；
 *       否则断言结果恰为 0.00（即四舍五入归零的合法情形）。</li>
 * </ul>
 */
class MoneyCalcByRatePropertyTest {

    /**
     * 金额生成器：覆盖大额域闭区间 [0.01, 999,999,999.99]，标度固定为 2 位小数。
     *
     * <p>jqwik 会自动将区间端点（0.01 与 999,999,999.99）纳入 edge cases，从而覆盖金额边界。</p>
     */
    @Provide
    Arbitrary<BigDecimal> amounts() {
        return Arbitraries.bigDecimals()
                .between(Money.MIN_AMOUNT, Money.MAX_LARGE)
                .ofScale(2);
    }

    /**
     * 比例生成器：覆盖 [0, 1] 闭区间，混合 2/4/6 位标度以充分触发四舍五入路径。
     *
     * <p>端点 0 与 1 由各子生成器的 edge cases 自动覆盖，对应"比例 0%、100%"边界。</p>
     */
    @Provide
    Arbitrary<BigDecimal> rates() {
        Arbitrary<BigDecimal> scale2 = Arbitraries.bigDecimals().between(BigDecimal.ZERO, BigDecimal.ONE).ofScale(2);
        Arbitrary<BigDecimal> scale4 = Arbitraries.bigDecimals().between(BigDecimal.ZERO, BigDecimal.ONE).ofScale(4);
        Arbitrary<BigDecimal> scale6 = Arbitraries.bigDecimals().between(BigDecimal.ZERO, BigDecimal.ONE).ofScale(6);
        return Arbitraries.oneOf(scale2, scale4, scale6);
    }

    // Feature: house-rental-platform, Property 31: 佣金/收入计算正确（金额×比例）——对任意成交金额与比例（佣金比例或平台分成比例，取值 0%–100%），计算结果等于 round(金额 × 比例, 2, HALF_UP)，且结果落在 0.01–999,999,999.99 元的金额域内。
    @Property(tries = 1000)
    void calcByRate_equalsRoundedProduct_andStaysInLargeDomain(
            @ForAll("amounts") BigDecimal amount,
            @ForAll("rates") BigDecimal rate) {

        BigDecimal actual = Money.calcByRate(amount, rate);

        // 独立 oracle：直接用原始 BigDecimal 运算计算 round(金额 × 比例, 2, HALF_UP)，
        // 不复用 Money 内部方法，确保为独立验证而非同义反复。
        BigDecimal expected = amount.multiply(rate).setScale(Money.SCALE, RoundingMode.HALF_UP);

        // (1) 计算正确性：数值相等且标度固定为 2。
        assertThat(actual).isEqualByComparingTo(expected);
        assertThat(actual.scale()).isEqualTo(Money.SCALE);

        // (2) 恒成立边界：结果落在 [0.00, 999,999,999.99]。
        assertThat(actual).isGreaterThanOrEqualTo(BigDecimal.ZERO);
        assertThat(actual).isLessThanOrEqualTo(Money.MAX_LARGE);

        // (3) 条件金额域成员：结果 ≥ 0.01 时必落在大额域；否则为四舍五入归零的合法 0.00。
        if (actual.compareTo(Money.MIN_AMOUNT) >= 0) {
            assertThat(Money.isLargeAmount(actual)).isTrue();
        } else {
            assertThat(actual).isEqualByComparingTo(BigDecimal.ZERO);
        }
    }

    // ---------------------------------------------------------------------
    // 边界 / 示例单元测试（补充属性测试，固定具体场景）
    // ---------------------------------------------------------------------

    /** 比例 0%（下界）：结果为 0.00。 */
    @Example
    void calcByRate_withZeroRate_returnsZero() {
        assertThat(Money.calcByRate(new BigDecimal("12345.67"), BigDecimal.ZERO))
                .isEqualByComparingTo(new BigDecimal("0.00"));
    }

    /** 比例 100%（上界）：结果等于规整后的金额本身。 */
    @Example
    void calcByRate_withFullRate_returnsRoundedAmount() {
        assertThat(Money.calcByRate(new BigDecimal("999999999.99"), BigDecimal.ONE))
                .isEqualByComparingTo(new BigDecimal("999999999.99"));
    }

    /** 四舍五入：1.00 × 0.125 = 0.125 → HALF_UP 进位为 0.13。 */
    @Example
    void calcByRate_roundsHalfUp() {
        assertThat(Money.calcByRate(new BigDecimal("1.00"), new BigDecimal("0.125")))
                .isEqualByComparingTo(new BigDecimal("0.13"));
    }

    /** 四舍五入（恰好 0.5 进位）：0.05 × 0.5 = 0.025 → HALF_UP 进位为 0.03。 */
    @Example
    void calcByRate_roundsExactHalfUp() {
        assertThat(Money.calcByRate(new BigDecimal("0.05"), new BigDecimal("0.5")))
                .isEqualByComparingTo(new BigDecimal("0.03"));
    }

    /** 比例越界（>1）：拒绝并抛出 IllegalArgumentException。 */
    @Example
    void calcByRate_rejectsRateAboveOne() {
        assertThatThrownBy(() -> Money.calcByRate(new BigDecimal("100.00"), new BigDecimal("1.0001")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    /** 比例越界（<0）：拒绝并抛出 IllegalArgumentException。 */
    @Example
    void calcByRate_rejectsNegativeRate() {
        assertThatThrownBy(() -> Money.calcByRate(new BigDecimal("100.00"), new BigDecimal("-0.01")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    /** 金额为空：拒绝并抛出 IllegalArgumentException。 */
    @Example
    void calcByRate_rejectsNullAmount() {
        assertThatThrownBy(() -> Money.calcByRate(null, new BigDecimal("0.10")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
