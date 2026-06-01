package com.rental.platform.common.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;

import org.junit.jupiter.api.Test;

/**
 * {@link AccessLogFilter} 单元测试：验证结果状态判定与日志行格式（请求方/接口/秒级时间/结果状态），
 * 并确认日志行不含敏感字段（令牌/查询串）。
 */
class AccessLogFilterTest {

    private final AccessLogFilter filter = new AccessLogFilter("Asia/Shanghai");

    @Test
    void resolveStatus_successBelow400() {
        assertEquals(AccessLogFilter.STATUS_SUCCESS, AccessLogFilter.resolveStatus(200));
        assertEquals(AccessLogFilter.STATUS_SUCCESS, AccessLogFilter.resolveStatus(201));
        assertEquals(AccessLogFilter.STATUS_SUCCESS, AccessLogFilter.resolveStatus(302));
    }

    @Test
    void resolveStatus_failureAtOrAbove400() {
        assertEquals(AccessLogFilter.STATUS_FAILURE, AccessLogFilter.resolveStatus(400));
        assertEquals(AccessLogFilter.STATUS_FAILURE, AccessLogFilter.resolveStatus(401));
        assertEquals(AccessLogFilter.STATUS_FAILURE, AccessLogFilter.resolveStatus(500));
    }

    @Test
    void formatLogLine_containsRequiredFields() {
        // 2024-01-02T03:04:05 Asia/Shanghai 对应的 epoch 秒
        Instant time = Instant.parse("2024-01-01T19:04:05Z"); // UTC，+8 后为 03:04:05
        String line = filter.formatLogLine(
                "user-123", "POST", "/order/create", time, 200, "trace-abc", 12L);

        assertTrue(line.contains("party=user-123"), line);
        assertTrue(line.contains("interface=POST /order/create"), line);
        assertTrue(line.contains("time=2024-01-02T03:04:05"), line);
        assertTrue(line.contains("status=SUCCESS"), line);
        assertTrue(line.contains("http=200"), line);
        assertTrue(line.contains("trace=trace-abc"), line);
        assertTrue(line.contains("cost=12ms"), line);
    }

    @Test
    void formatLogLine_failureStatusFor4xx() {
        Instant time = Instant.parse("2024-01-01T19:04:05Z");
        String line = filter.formatLogLine(
                "anonymous", "GET", "/user/profile", time, 401, null, 3L);
        assertTrue(line.contains("status=FAILURE"), line);
        assertTrue(line.contains("trace=-"), line);
    }

    @Test
    void formatLogLine_doesNotLeakSensitiveValues() {
        // 即便调用方误传含敏感语义的字段，格式化函数也只输出我们显式拼装的非敏感字段；
        // 这里验证我们不会把查询串/令牌拼进去：path 不含 '?'，且无 Authorization 字样。
        Instant time = Instant.parse("2024-01-01T19:04:05Z");
        String line = filter.formatLogLine(
                "10.0.0.1", "POST", "/pay/callback", time, 200, "t1", 5L);
        assertFalse(line.contains("Authorization"), line);
        assertFalse(line.contains("password"), line);
        assertFalse(line.contains("?"), line);
    }

    @Test
    void formatLogLine_blankFieldsBecomePlaceholder() {
        Instant time = Instant.parse("2024-01-01T19:04:05Z");
        String line = filter.formatLogLine(
                "  ", "POST", "  ", time, 200, "", 0L);
        assertTrue(line.contains("party=-"), line);
        assertTrue(line.contains("interface=POST -"), line);
    }
}
