package com.rental.platform.auth.lockout;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 账户/验证码锁定策略——<b>纯函数式</b>判定核心。
 *
 * <p>本类封装"滚动窗口内连续失败达到阈值即锁定固定时长"的判定逻辑，对应：</p>
 * <ul>
 *   <li>需求 26.5：同一账户在 <b>15 分钟</b>滚动窗口内连续 <b>5</b> 次登录失败 → 锁定登录 <b>15 分钟</b>；</li>
 *   <li>需求 1.5：同一手机号在 <b>10 分钟</b>内连续 <b>5</b> 次验证码错误 → 锁定验证码校验 <b>10 分钟</b>。</li>
 * </ul>
 *
 * <h2>为何抽取为纯函数</h2>
 * <p>{@link #decide(List, Instant)} 不依赖 Redis、Spring 容器或系统时钟：它仅接收一份
 * <b>失败时间戳列表</b>与一个<b>评估时刻 {@code now}</b>，返回确定性的 {@link LockoutDecision}。
 * 这使得正确性属性（任务 3.5 / Property 40）可在不连接任何外部依赖的前提下，对任意失败序列
 * 与任意评估时刻进行确定性断言。Redis 仅用于在分布式环境下持久化"失败时间戳列表"本身，
 * 不参与判定逻辑。</p>
 *
 * <h2>判定语义（精确定义）</h2>
 * <p>设失败时间戳升序排列为 {@code t[0] <= t[1] <= ... <= t[n-1]}，阈值为 {@code threshold}（=5），
 * 窗口为 {@code window}，锁定时长为 {@code lockDuration}：</p>
 * <ol>
 *   <li><b>触发</b>：对任意连续的 {@code threshold} 个失败 {@code t[i..i+threshold-1]}，若其跨度
 *       {@code t[i+threshold-1] - t[i] <= window}（即这 {@code threshold} 次失败同处于一个长度为
 *       {@code window} 的滚动窗口内），则在第 {@code threshold} 次失败时刻
 *       {@code trigger = t[i+threshold-1]} 触发一次锁定，锁定区间为 {@code [trigger, trigger + lockDuration)}。</li>
 *   <li><b>命中</b>：在评估时刻 {@code now}，若存在某个触发时刻 {@code trigger <= now} 且
 *       {@code now < trigger + lockDuration}，则判定为锁定；剩余时长取所有命中区间中
 *       {@code (trigger + lockDuration) - now} 的<b>最大值</b>（重叠锁定取最晚解锁时间）。</li>
 *   <li><b>未命中</b>：否则未锁定，剩余时长为 0。</li>
 * </ol>
 *
 * <p>调用方约定：失败时间戳列表为「自上次成功（或上次重置）以来的连续失败」。一次成功登录/验证
 * 应清空该列表（见 {@link LockoutService#reset(String)}），从而严格对应需求中"连续失败"的语义。</p>
 */
public final class LockoutPolicy {

    /** 滚动窗口长度（统计失败的时间范围）。 */
    private final Duration window;

    /** 触发锁定所需的失败次数阈值。 */
    private final int threshold;

    /** 触发后锁定的持续时长。 */
    private final Duration lockDuration;

    /**
     * 构造一个锁定策略。
     *
     * @param window       滚动窗口长度，必须为正
     * @param threshold    触发阈值（失败次数），必须 ≥ 1
     * @param lockDuration 锁定持续时长，必须为正
     * @throws IllegalArgumentException 当参数非法时
     */
    public LockoutPolicy(Duration window, int threshold, Duration lockDuration) {
        Objects.requireNonNull(window, "window 不能为空");
        Objects.requireNonNull(lockDuration, "lockDuration 不能为空");
        if (window.isNegative() || window.isZero()) {
            throw new IllegalArgumentException("window 必须为正");
        }
        if (threshold < 1) {
            throw new IllegalArgumentException("threshold 必须 ≥ 1");
        }
        if (lockDuration.isNegative() || lockDuration.isZero()) {
            throw new IllegalArgumentException("lockDuration 必须为正");
        }
        this.window = window;
        this.threshold = threshold;
        this.lockDuration = lockDuration;
    }

    /**
     * 账户登录锁定策略（需求 26.5）：15 分钟滚动窗口、5 次失败、锁定 15 分钟。
     *
     * @return 账户登录锁定策略
     */
    public static LockoutPolicy accountLogin() {
        return new LockoutPolicy(Duration.ofMinutes(15), 5, Duration.ofMinutes(15));
    }

    /**
     * 验证码锁定策略（需求 1.5）：10 分钟滚动窗口、5 次错误、锁定 10 分钟。
     *
     * @return 验证码锁定策略
     */
    public static LockoutPolicy verificationCode() {
        return new LockoutPolicy(Duration.ofMinutes(10), 5, Duration.ofMinutes(10));
    }

    /** @return 滚动窗口长度。 */
    public Duration window() {
        return window;
    }

    /** @return 触发阈值（失败次数）。 */
    public int threshold() {
        return threshold;
    }

    /** @return 锁定持续时长。 */
    public Duration lockDuration() {
        return lockDuration;
    }

    /**
     * 依据失败时间戳列表与评估时刻，确定性地判定锁定状态。
     *
     * <p>本方法不修改入参；会在内部对时间戳进行升序拷贝排序，因此调用方无需保证有序。</p>
     *
     * @param failureTimestamps 失败时间戳列表（可乱序，可含重复，可为空；{@code null} 视为空）
     * @param now               评估时刻，不能为空
     * @return 锁定判定结果（是否锁定 + 剩余时长）
     */
    public LockoutDecision decide(List<Instant> failureTimestamps, Instant now) {
        Objects.requireNonNull(now, "now 不能为空");

        if (failureTimestamps == null || failureTimestamps.size() < threshold) {
            return LockoutDecision.UNLOCKED;
        }

        // 防御性拷贝并升序排序，避免对入参产生副作用，并允许调用方传入乱序数据
        List<Instant> sorted = new ArrayList<>(failureTimestamps.size());
        for (Instant ts : failureTimestamps) {
            if (ts != null) {
                sorted.add(ts);
            }
        }
        if (sorted.size() < threshold) {
            return LockoutDecision.UNLOCKED;
        }
        sorted.sort(null);

        Duration maxRemaining = null;

        // 滑动窗口：检查每一组连续的 threshold 个失败是否同处于一个 window 内
        for (int i = 0; i + threshold - 1 < sorted.size(); i++) {
            Instant first = sorted.get(i);
            Instant last = sorted.get(i + threshold - 1);
            Duration span = Duration.between(first, last);
            if (span.compareTo(window) <= 0) {
                // 第 threshold 次失败时刻触发锁定
                Instant trigger = last;
                Instant lockEnd = trigger.plus(lockDuration);
                // 命中条件：trigger <= now < lockEnd
                if (!trigger.isAfter(now) && now.isBefore(lockEnd)) {
                    Duration remaining = Duration.between(now, lockEnd);
                    if (maxRemaining == null || remaining.compareTo(maxRemaining) > 0) {
                        maxRemaining = remaining;
                    }
                }
            }
        }

        if (maxRemaining == null) {
            return LockoutDecision.UNLOCKED;
        }
        return LockoutDecision.locked(maxRemaining);
    }
}
