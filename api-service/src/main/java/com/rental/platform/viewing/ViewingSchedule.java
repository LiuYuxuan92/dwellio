package com.rental.platform.viewing;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * 带看定时任务纯判定（无状态、确定性，需求 3.5/7.8）。
 *
 * <p>将"何时提醒承租人"与"何时转待跟进"的判定抽取为纯函数，便于属性/单元测试以可控时间驱动，
 * 不依赖真实定时器与系统时钟：</p>
 * <ul>
 *   <li>{@link #shouldRemind}：已确认带看，在看房前 60min（±5min 容差窗口）内应提醒承租人（需求 3.5）；</li>
 *   <li>{@link #shouldFollowUp}：已确认带看，看房时间过去 &gt;24h 且未录结果应转"待跟进"（需求 7.8）。</li>
 * </ul>
 */
public final class ViewingSchedule {

    /** 提醒提前量：看房前 60 分钟（需求 3.5）。 */
    public static final Duration REMIND_LEAD = Duration.ofMinutes(60);

    /** 提醒容差：±5 分钟（需求 3.5）。 */
    public static final Duration REMIND_TOLERANCE = Duration.ofMinutes(5);

    /** 待跟进阈值：看房时间过去超过 24 小时（需求 7.8）。 */
    public static final Duration FOLLOW_UP_AFTER = Duration.ofHours(24);

    private ViewingSchedule() {
        throw new AssertionError("工具类禁止实例化");
    }

    /**
     * 判定某已确认带看在 {@code now} 是否应提醒承租人（需求 3.5）。
     *
     * <p>提醒触发当且仅当：带看为"已确认"，且 {@code now} 落在
     * {@code [expectTime - 65min, expectTime - 55min]} 容差窗口内（即距看房约 60 分钟 ±5 分钟）。</p>
     *
     * @param status     带看状态
     * @param expectTime 期望看房时间
     * @param now        当前时刻
     * @return 应提醒返回 {@code true}
     */
    public static boolean shouldRemind(String status, LocalDateTime expectTime, LocalDateTime now) {
        if (!ViewingStatus.CONFIRMED.equals(status) || expectTime == null || now == null) {
            return false;
        }
        LocalDateTime windowStart = expectTime.minus(REMIND_LEAD).minus(REMIND_TOLERANCE);
        LocalDateTime windowEnd = expectTime.minus(REMIND_LEAD).plus(REMIND_TOLERANCE);
        return !now.isBefore(windowStart) && !now.isAfter(windowEnd);
    }

    /**
     * 判定某已确认带看在 {@code now} 是否应转"待跟进"（需求 7.8）。
     *
     * <p>触发当且仅当：带看为"已确认"（未录结果，因为录结果会转"已完成"），且看房时间已过去超过 24 小时
     * （{@code now > expectTime + 24h}）。</p>
     *
     * @param status     带看状态
     * @param expectTime 期望看房时间
     * @param now        当前时刻
     * @return 应转待跟进返回 {@code true}
     */
    public static boolean shouldFollowUp(String status, LocalDateTime expectTime, LocalDateTime now) {
        if (!ViewingStatus.CONFIRMED.equals(status) || expectTime == null || now == null) {
            return false;
        }
        return now.isAfter(expectTime.plus(FOLLOW_UP_AFTER));
    }
}
