package com.rental.platform.analytics;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.IsoFields;

/**
 * 时间统计粒度（日/周/月，需求 15.1）。
 *
 * <p>{@link #bucketKey(LocalDate)} 将成交日期映射为该粒度下的分组键：</p>
 * <ul>
 *   <li>{@link #DAY}：{@code yyyy-MM-dd}；</li>
 *   <li>{@link #WEEK}：{@code yyyy-Www}（ISO 周）；</li>
 *   <li>{@link #MONTH}：{@code yyyy-MM}。</li>
 * </ul>
 */
public enum TimeGranularity {

    /** 日粒度。 */
    DAY,

    /** 周粒度（ISO 周）。 */
    WEEK,

    /** 月粒度。 */
    MONTH;

    private static final DateTimeFormatter DAY_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter MONTH_FMT = DateTimeFormatter.ofPattern("yyyy-MM");

    /**
     * 计算给定日期在本粒度下的分组键。
     *
     * @param date 成交日期
     * @return 分组键
     */
    public String bucketKey(LocalDate date) {
        return switch (this) {
            case DAY -> date.format(DAY_FMT);
            case WEEK -> {
                int week = date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
                int weekYear = date.get(IsoFields.WEEK_BASED_YEAR);
                yield String.format("%d-W%02d", weekYear, week);
            }
            case MONTH -> date.format(MONTH_FMT);
        };
    }

    /**
     * 由字符串解析粒度，未识别默认 {@link #DAY}。
     *
     * @param raw 粒度字符串（day/week/month，大小写不敏感）
     * @return 解析的粒度
     */
    public static TimeGranularity fromNullable(String raw) {
        if (raw == null) {
            return DAY;
        }
        return switch (raw.trim().toLowerCase()) {
            case "week" -> WEEK;
            case "month" -> MONTH;
            default -> DAY;
        };
    }
}
