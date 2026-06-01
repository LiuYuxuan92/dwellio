package com.rental.platform.notification;

import java.time.Duration;
import java.util.List;

/**
 * 消息重试策略（纯函数，需求 18.3/18.5，对应 Property 35）。
 *
 * <p>消息发送失败后按递增间隔最多重试 {@value #MAX_RETRIES} 次：30s → 2.5min → 5min；超过上限后标记失败、
 * 不再重试。本类不依赖外部资源，可被属性测试（Property 35，任务 17.7）直接驱动。</p>
 */
public final class NotificationRetryPolicy {

    /** 最大重试次数（需求 18.3）。 */
    public static final int MAX_RETRIES = 3;

    /** 递增重试间隔：第 1/2/3 次重试分别等待 30s / 2.5min / 5min（需求 18.3）。 */
    private static final List<Duration> BACKOFFS = List.of(
            Duration.ofSeconds(30),
            Duration.ofSeconds(150),
            Duration.ofMinutes(5));

    private NotificationRetryPolicy() {
        throw new AssertionError("工具类禁止实例化");
    }

    /**
     * 判断在已重试 {@code retryCount} 次后是否还应继续重试。
     *
     * @param retryCount 已重试次数（≥0）
     * @return 当 {@code retryCount < MAX_RETRIES} 时返回 {@code true}（仍可重试）
     */
    public static boolean shouldRetry(int retryCount) {
        return retryCount < MAX_RETRIES;
    }

    /**
     * 返回第 {@code attempt} 次重试（1-based）应等待的间隔。
     *
     * @param attempt 第几次重试（1–{@value #MAX_RETRIES}）
     * @return 该次重试的等待间隔
     * @throws IllegalArgumentException 当 {@code attempt} 不在 1–{@value #MAX_RETRIES} 范围
     */
    public static Duration backoffFor(int attempt) {
        if (attempt < 1 || attempt > MAX_RETRIES) {
            throw new IllegalArgumentException("重试序号须在 1–" + MAX_RETRIES + " 之间");
        }
        return BACKOFFS.get(attempt - 1);
    }
}
