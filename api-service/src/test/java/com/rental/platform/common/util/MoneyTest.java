package com.rental.platform.common.util;

import com.rental.platform.common.util.Money.Domain;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 金额计算与校验工具 {@link Money} 单元测试。
 *
 * <p>覆盖任务 1.3 的三项核心逻辑：金额规整（round, 2位, HALF_UP）、
 * 三个金额域校验（大/中/小额）与金额×比例计算（calcByRate）。</p>
 */
class MoneyTest {

    @Nested
    @DisplayName("round：规整为 2 位小数（HALF_UP）")
    class RoundTests {

        @Test
        @DisplayName("整数补零为两位小数")
        void roundsIntegerToTwoDecimals() {
            assertEquals(new BigDecimal("10.00"), Money.round(new BigDecimal("10")));
        }

        @Test
        @DisplayName("多余小数位按 HALF_UP 进位")
        void roundsHalfUp() {
            assertEquals(new BigDecimal("1.24"), Money.round(new BigDecimal("1.235")));
            assertEquals(new BigDecimal("1.23"), Money.round(new BigDecimal("1.234")));
        }

        @Test
        @DisplayName("结果标度恒为 2")
        void resultScaleIsTwo() {
            assertEquals(2, Money.round(new BigDecimal("7")).scale());
            assertEquals(2, Money.round(new BigDecimal("7.1")).scale());
        }

        @Test
        @DisplayName("入参为 null 抛出 IllegalArgumentException")
        void rejectsNull() {
            assertThrows(IllegalArgumentException.class, () -> Money.round(null));
        }
    }

    @Nested
    @DisplayName("金额域校验：大/中/小额边界")
    class DomainTests {

        @Test
        @DisplayName("下限 0.01 元各域均合法")
        void lowerBoundInclusive() {
            assertTrue(Money.isLargeAmount(new BigDecimal("0.01")));
            assertTrue(Money.isMediumAmount(new BigDecimal("0.01")));
            assertTrue(Money.isSmallAmount(new BigDecimal("0.01")));
        }

        @Test
        @DisplayName("大额域上限 999,999,999.99 合法、超出非法")
        void largeUpperBound() {
            assertTrue(Money.isLargeAmount(new BigDecimal("999999999.99")));
            assertFalse(Money.isLargeAmount(new BigDecimal("1000000000.00")));
        }

        @Test
        @DisplayName("中额域上限 99,999,999.99 合法、超出非法")
        void mediumUpperBound() {
            assertTrue(Money.isMediumAmount(new BigDecimal("99999999.99")));
            assertFalse(Money.isMediumAmount(new BigDecimal("100000000.00")));
        }

        @Test
        @DisplayName("小额域上限 9,999,999.99 合法、超出非法")
        void smallUpperBound() {
            assertTrue(Money.isSmallAmount(new BigDecimal("9999999.99")));
            assertFalse(Money.isSmallAmount(new BigDecimal("10000000.00")));
        }

        @Test
        @DisplayName("低于下限（0 或负数）均非法")
        void belowLowerBound() {
            assertFalse(Money.isLargeAmount(BigDecimal.ZERO));
            assertFalse(Money.isMediumAmount(new BigDecimal("0.00")));
            assertFalse(Money.isSmallAmount(new BigDecimal("-1.00")));
        }

        @Test
        @DisplayName("精度超过 2 位小数视为非法")
        void rejectsExcessivePrecision() {
            assertFalse(Money.isLargeAmount(new BigDecimal("100.001")));
            assertFalse(Money.isSmallAmount(new BigDecimal("0.011")));
        }

        @Test
        @DisplayName("尾随零不改变取值，10.000 等同 10.00，合法")
        void trailingZeroIsValid() {
            assertTrue(Money.isMediumAmount(new BigDecimal("10.000")));
        }

        @Test
        @DisplayName("null 金额返回 false 而非抛异常")
        void nullAmountIsFalse() {
            assertFalse(Money.isInDomain(null, Domain.LARGE));
        }

        @Test
        @DisplayName("isInDomain 的 domain 为 null 抛异常")
        void nullDomainThrows() {
            assertThrows(IllegalArgumentException.class,
                    () -> Money.isInDomain(new BigDecimal("1.00"), null));
        }

        @Test
        @DisplayName("requireInDomain 合法返回规整金额，非法抛异常")
        void requireInDomainBehavior() {
            assertEquals(new BigDecimal("12.30"),
                    Money.requireInDomain(new BigDecimal("12.3"), Domain.SMALL));
            assertThrows(IllegalArgumentException.class,
                    () -> Money.requireInDomain(new BigDecimal("10000000.00"), Domain.SMALL));
            assertThrows(IllegalArgumentException.class,
                    () -> Money.requireInDomain(null, Domain.LARGE));
        }
    }

    @Nested
    @DisplayName("calcByRate：round(金额 × 比例, 2, HALF_UP)")
    class CalcByRateTests {

        @Test
        @DisplayName("常规比例计算并四舍五入")
        void multipliesAndRounds() {
            // 1000.00 × 0.15 = 150.00
            assertEquals(new BigDecimal("150.00"),
                    Money.calcByRate(new BigDecimal("1000.00"), new BigDecimal("0.15")));
        }

        @Test
        @DisplayName("HALF_UP 进位生效：100.00 × 0.125 = 12.50")
        void halfUpRounding() {
            assertEquals(new BigDecimal("12.50"),
                    Money.calcByRate(new BigDecimal("100.00"), new BigDecimal("0.125")));
        }

        @Test
        @DisplayName("HALF_UP 进位生效：0.01 × 0.5 = 0.01（0.005 进位）")
        void halfUpRoundsAtBoundary() {
            assertEquals(new BigDecimal("0.01"),
                    Money.calcByRate(new BigDecimal("0.01"), new BigDecimal("0.5")));
        }

        @Test
        @DisplayName("比例为 0 时结果为 0.00")
        void zeroRate() {
            assertEquals(new BigDecimal("0.00"),
                    Money.calcByRate(new BigDecimal("888.88"), BigDecimal.ZERO));
        }

        @Test
        @DisplayName("比例为 1 时结果等于规整后的原金额")
        void fullRate() {
            assertEquals(new BigDecimal("888.88"),
                    Money.calcByRate(new BigDecimal("888.88"), BigDecimal.ONE));
        }

        @Test
        @DisplayName("结果标度恒为 2")
        void resultScaleIsTwo() {
            assertEquals(2, Money.calcByRate(new BigDecimal("3"), new BigDecimal("0.3")).scale());
        }

        @Test
        @DisplayName("基数金额为 null 抛异常")
        void nullAmountThrows() {
            assertThrows(IllegalArgumentException.class,
                    () -> Money.calcByRate(null, new BigDecimal("0.5")));
        }

        @Test
        @DisplayName("比例为 null 抛异常")
        void nullRateThrows() {
            assertThrows(IllegalArgumentException.class,
                    () -> Money.calcByRate(new BigDecimal("100.00"), null));
        }

        @Test
        @DisplayName("比例越界（<0 或 >1）抛异常")
        void outOfRangeRateThrows() {
            assertThrows(IllegalArgumentException.class,
                    () -> Money.calcByRate(new BigDecimal("100.00"), new BigDecimal("-0.01")));
            assertThrows(IllegalArgumentException.class,
                    () -> Money.calcByRate(new BigDecimal("100.00"), new BigDecimal("1.01")));
        }
    }

    @Nested
    @DisplayName("isValidRate：比例区间 [0, 1]")
    class RateValidationTests {

        @Test
        @DisplayName("边界 0 与 1 合法")
        void boundsInclusive() {
            assertTrue(Money.isValidRate(BigDecimal.ZERO));
            assertTrue(Money.isValidRate(BigDecimal.ONE));
            assertTrue(Money.isValidRate(new BigDecimal("0.5")));
        }

        @Test
        @DisplayName("越界与 null 非法")
        void outOfRangeOrNull() {
            assertFalse(Money.isValidRate(new BigDecimal("-0.0001")));
            assertFalse(Money.isValidRate(new BigDecimal("1.0001")));
            assertFalse(Money.isValidRate(null));
        }
    }
}
