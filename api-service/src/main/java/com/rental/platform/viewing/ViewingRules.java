package com.rental.platform.viewing;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * 带看业务纯校验规则（无状态、确定性，可被属性测试驱动）。
 *
 * <p>集中承载带看的两类纯判定，便于属性测试（Property 8 预约时间窗，任务 7.2；Property 16 反馈录入，
 * 任务 7.5）以全量随机输入直接驱动，无需数据库：</p>
 * <ul>
 *   <li>{@link #isReservationTimeValid}：期望看房时间须 &gt; 当前时刻且 ≤ 当前 + 30 自然日（需求 3.1/3.2）；</li>
 *   <li>{@link #isFeedbackValid}：带看反馈长度须为 1–1000 字符（需求 7.4/7.7）。</li>
 * </ul>
 */
public final class ViewingRules {

    /** 预约可选时间窗上限：自当前时刻起 30 自然日（需求 3.2）。 */
    public static final Duration RESERVATION_WINDOW = Duration.ofDays(30);

    /** 反馈最小长度（字符，需求 7.4/7.7）。 */
    public static final int FEEDBACK_MIN_LENGTH = 1;

    /** 反馈最大长度（字符，需求 7.4/7.7）。 */
    public static final int FEEDBACK_MAX_LENGTH = 1000;

    private ViewingRules() {
        throw new AssertionError("工具类禁止实例化");
    }

    /**
     * 校验预约期望看房时间是否合法（需求 3.1/3.2）。
     *
     * <p>合法当且仅当：{@code expectTime} 严格晚于 {@code now}，且不晚于 {@code now + 30 自然日}。
     * 边界约定：恰好等于 {@code now} 非法（须严格晚于现在）；恰好等于 {@code now + 30 天} 合法（闭区间上界）。</p>
     *
     * @param expectTime 期望看房时间，允许为 {@code null}（视为非法）
     * @param now        当前时刻，不能为 {@code null}
     * @return 时间落在 {@code (now, now+30d]} 区间内返回 {@code true}
     */
    public static boolean isReservationTimeValid(LocalDateTime expectTime, LocalDateTime now) {
        if (expectTime == null || now == null) {
            return false;
        }
        if (!expectTime.isAfter(now)) {
            return false;
        }
        LocalDateTime upperBound = now.plus(RESERVATION_WINDOW);
        return !expectTime.isAfter(upperBound);
    }

    /**
     * 校验带看反馈是否合法：长度 1–1000 字符（需求 7.4/7.7）。
     *
     * @param feedback 反馈内容，允许为 {@code null}（视为非法）
     * @return 长度落在 [1, 1000] 返回 {@code true}
     */
    public static boolean isFeedbackValid(String feedback) {
        if (feedback == null) {
            return false;
        }
        int length = feedback.length();
        return length >= FEEDBACK_MIN_LENGTH && length <= FEEDBACK_MAX_LENGTH;
    }
}
