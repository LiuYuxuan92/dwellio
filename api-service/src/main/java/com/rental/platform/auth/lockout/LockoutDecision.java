package com.rental.platform.auth.lockout;

import java.time.Duration;
import java.util.Objects;

/**
 * 锁定判定结果（不可变值对象）。
 *
 * <p>由纯函数 {@link LockoutPolicy#decide(java.util.List, java.time.Instant)} 产出，描述在某一
 * 评估时刻账户/验证码是否处于锁定状态，以及若锁定则剩余的锁定时长。</p>
 *
 * @param locked    是否处于锁定状态
 * @param remaining 剩余锁定时长；未锁定时为 {@link Duration#ZERO}，锁定时为正值
 */
public record LockoutDecision(boolean locked, Duration remaining) {

    /**
     * 紧凑构造器：规范化未锁定时的剩余时长，并对非法组合做防御。
     */
    public LockoutDecision {
        Objects.requireNonNull(remaining, "remaining 不能为空");
        if (!locked) {
            // 未锁定时剩余时长恒为 0，避免出现 (false, 正数) 这类自相矛盾的状态
            remaining = Duration.ZERO;
        }
        if (remaining.isNegative()) {
            remaining = Duration.ZERO;
        }
    }

    /** 未锁定的判定结果（剩余时长为 0）。 */
    public static final LockoutDecision UNLOCKED = new LockoutDecision(false, Duration.ZERO);

    /**
     * 构造一个锁定结果。
     *
     * @param remaining 剩余锁定时长（应为正值）
     * @return 锁定判定结果
     */
    public static LockoutDecision locked(Duration remaining) {
        return new LockoutDecision(true, remaining);
    }

    /** @return 剩余锁定秒数（向上取整，便于对外提示"剩余 N 秒"）。 */
    public long remainingSeconds() {
        if (!locked) {
            return 0L;
        }
        // 向上取整：剩余 0.1 秒也应提示为 1 秒，避免提示"剩余 0 秒"却仍被拒绝
        long millis = remaining.toMillis();
        return (millis + 999L) / 1000L;
    }
}
