package com.rental.platform.common.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 金额计算与校验工具。
 *
 * <p>平台金额统一使用 {@link BigDecimal} 表示，标度（小数位）固定为 {@link #SCALE}=2，
 * 半数进位策略固定为 {@link RoundingMode#HALF_UP}（四舍五入），与需求 22.1
 * "四舍五入保留到 0.01 元" 及全局序列化约定一致。</p>
 *
 * <p>本工具提供三类能力：</p>
 * <ul>
 *   <li>{@link #round(BigDecimal)}：将任意金额规整为 2 位小数（HALF_UP）。</li>
 *   <li>金额域校验：针对三个业务金额域（大额/中额/小额）提供布尔判定与抛异常的强校验变体。</li>
 *   <li>{@link #calcByRate(BigDecimal, BigDecimal)}：按 {@code round(金额 × 比例, 2, HALF_UP)}
 *       计算佣金/收入等派生金额，比例取值范围 [0, 1]。</li>
 * </ul>
 *
 * <p>金额域定义（下限统一为 0.01 元，对应数据库 {@code DECIMAL} 精度上限）：</p>
 * <table border="1">
 *   <caption>金额域上下界</caption>
 *   <tr><th>域</th><th>范围</th><th>典型用途</th></tr>
 *   <tr><td>{@link Domain#LARGE}</td><td>0.01 – 999,999,999.99</td>
 *       <td>总账分录、平台收入、二手交易、佣金/结算金额（DECIMAL(14,2)）</td></tr>
 *   <tr><td>{@link Domain#MEDIUM}</td><td>0.01 – 99,999,999.99</td>
 *       <td>租赁订单成交金额（DECIMAL(12,2)）</td></tr>
 *   <tr><td>{@link Domain#SMALL}</td><td>0.01 – 9,999,999.99</td>
 *       <td>房源月租价格</td></tr>
 * </table>
 *
 * <p>本类为不可实例化的工具类，所有方法均为静态方法且线程安全。</p>
 */
public final class Money {

    /** 金额统一标度（小数位数）。 */
    public static final int SCALE = 2;

    /** 金额统一进位策略：四舍五入。 */
    public static final RoundingMode ROUNDING = RoundingMode.HALF_UP;

    /** 金额域统一下限：0.01 元。 */
    public static final BigDecimal MIN_AMOUNT = new BigDecimal("0.01");

    /** 大额域上限：999,999,999.99 元（对应 DECIMAL(14,2)）。 */
    public static final BigDecimal MAX_LARGE = new BigDecimal("999999999.99");

    /** 中额域上限：99,999,999.99 元（租赁订单成交金额，对应 DECIMAL(12,2)）。 */
    public static final BigDecimal MAX_MEDIUM = new BigDecimal("99999999.99");

    /** 小额域上限：9,999,999.99 元（房源月租价格）。 */
    public static final BigDecimal MAX_SMALL = new BigDecimal("9999999.99");

    /** 比例下限：0（0%）。 */
    public static final BigDecimal MIN_RATE = BigDecimal.ZERO;

    /** 比例上限：1（100%）。 */
    public static final BigDecimal MAX_RATE = BigDecimal.ONE;

    private Money() {
        throw new AssertionError("工具类禁止实例化");
    }

    /**
     * 业务金额域，定义合法金额的闭区间 {@code [min, max]}。
     */
    public enum Domain {
        /** 大额域：0.01 – 999,999,999.99 元（DECIMAL(14,2)）。 */
        LARGE(MIN_AMOUNT, MAX_LARGE),
        /** 中额域：0.01 – 99,999,999.99 元（租赁订单，DECIMAL(12,2)）。 */
        MEDIUM(MIN_AMOUNT, MAX_MEDIUM),
        /** 小额域：0.01 – 9,999,999.99 元（房源价格）。 */
        SMALL(MIN_AMOUNT, MAX_SMALL);

        private final BigDecimal min;
        private final BigDecimal max;

        Domain(BigDecimal min, BigDecimal max) {
            this.min = min;
            this.max = max;
        }

        /** @return 该域下限（含）。 */
        public BigDecimal min() {
            return min;
        }

        /** @return 该域上限（含）。 */
        public BigDecimal max() {
            return max;
        }
    }

    /**
     * 将金额规整为 2 位小数（HALF_UP）。
     *
     * @param amount 原始金额，不可为 {@code null}
     * @return 标度为 2、按四舍五入处理后的金额
     * @throws IllegalArgumentException 当 {@code amount} 为 {@code null}
     */
    public static BigDecimal round(BigDecimal amount) {
        if (amount == null) {
            throw new IllegalArgumentException("金额不能为空");
        }
        return amount.setScale(SCALE, ROUNDING);
    }

    /**
     * 判断金额是否落在指定金额域内。
     *
     * <p>合法金额需同时满足：非空、精度不超过 2 位小数（即不会因四舍五入而改变取值）、
     * 且数值落在域的闭区间 {@code [min, max]} 内。</p>
     *
     * @param amount 待校验金额，允许为 {@code null}（返回 {@code false}）
     * @param domain 目标金额域，不可为 {@code null}
     * @return 当且仅当金额合法且落在该域内时返回 {@code true}
     * @throws IllegalArgumentException 当 {@code domain} 为 {@code null}
     */
    public static boolean isInDomain(BigDecimal amount, Domain domain) {
        if (domain == null) {
            throw new IllegalArgumentException("金额域不能为空");
        }
        if (amount == null || !hasValidScale(amount)) {
            return false;
        }
        return amount.compareTo(domain.min()) >= 0 && amount.compareTo(domain.max()) <= 0;
    }

    /**
     * 判断金额是否落在大额域（0.01 – 999,999,999.99 元）内。
     *
     * @param amount 待校验金额，允许为 {@code null}
     * @return 是否落在大额域内
     */
    public static boolean isLargeAmount(BigDecimal amount) {
        return isInDomain(amount, Domain.LARGE);
    }

    /**
     * 判断金额是否落在中额域（0.01 – 99,999,999.99 元，租赁订单）内。
     *
     * @param amount 待校验金额，允许为 {@code null}
     * @return 是否落在中额域内
     */
    public static boolean isMediumAmount(BigDecimal amount) {
        return isInDomain(amount, Domain.MEDIUM);
    }

    /**
     * 判断金额是否落在小额域（0.01 – 9,999,999.99 元，房源价格）内。
     *
     * @param amount 待校验金额，允许为 {@code null}
     * @return 是否落在小额域内
     */
    public static boolean isSmallAmount(BigDecimal amount) {
        return isInDomain(amount, Domain.SMALL);
    }

    /**
     * 强校验金额落在指定金额域内，校验通过则返回规整为 2 位小数后的金额。
     *
     * @param amount 待校验金额
     * @param domain 目标金额域，不可为 {@code null}
     * @return 标度为 2 的合法金额
     * @throws IllegalArgumentException 当金额为空、精度超过 2 位或超出域范围
     */
    public static BigDecimal requireInDomain(BigDecimal amount, Domain domain) {
        if (!isInDomain(amount, domain)) {
            throw new IllegalArgumentException(String.format(
                    "金额非法：期望落在 [%s, %s] 且保留两位小数，实际为 %s",
                    domain.min().toPlainString(), domain.max().toPlainString(),
                    amount == null ? "null" : amount.toPlainString()));
        }
        return round(amount);
    }

    /**
     * 判断比例是否合法（非空且落在闭区间 [0, 1] 内）。
     *
     * @param rate 待校验比例，允许为 {@code null}（返回 {@code false}）
     * @return 是否为合法比例
     */
    public static boolean isValidRate(BigDecimal rate) {
        return rate != null
                && rate.compareTo(MIN_RATE) >= 0
                && rate.compareTo(MAX_RATE) <= 0;
    }

    /**
     * 按 {@code round(金额 × 比例, 2, HALF_UP)} 计算派生金额（佣金、平台分成等）。
     *
     * <p>该方法只负责"金额 × 比例并四舍五入到 2 位"这一纯计算，不对入参金额或计算结果
     * 施加金额域约束（例如比例为 0 时结果为 0.00，是否合法由调用方依据具体业务域判定）。</p>
     *
     * @param amount 基数金额（如成交金额），不可为 {@code null}
     * @param rate   比例，取值范围 [0, 1]，不可为 {@code null}
     * @return {@code round(amount × rate, 2, HALF_UP)}，标度为 2
     * @throws IllegalArgumentException 当 {@code amount} 为空，或比例为空 / 不在 [0, 1] 区间内
     */
    public static BigDecimal calcByRate(BigDecimal amount, BigDecimal rate) {
        if (amount == null) {
            throw new IllegalArgumentException("基数金额不能为空");
        }
        if (!isValidRate(rate)) {
            throw new IllegalArgumentException(String.format(
                    "比例非法：期望落在 [0, 1] 区间，实际为 %s",
                    rate == null ? "null" : rate.toPlainString()));
        }
        return round(amount.multiply(rate));
    }

    /**
     * 判断金额精度是否不超过 2 位小数：即按 2 位四舍五入后取值不变。
     *
     * @param amount 非空金额
     * @return 精度合法返回 {@code true}
     */
    private static boolean hasValidScale(BigDecimal amount) {
        return amount.compareTo(amount.setScale(SCALE, ROUNDING)) == 0;
    }
}
