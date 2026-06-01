package com.rental.platform.common.web;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * traceId 上下文 {@link TraceContext} 单元测试。
 */
class TraceContextTest {

    @AfterEach
    void tearDown() {
        TraceContext.clear();
    }

    @Test
    @DisplayName("generate 生成 32 位十六进制且每次不同")
    void generateProducesUnique32Hex() {
        String a = TraceContext.generate();
        String b = TraceContext.generate();
        assertEquals(32, a.length());
        assertTrue(a.matches("[0-9a-f]{32}"), "应为 32 位小写十六进制: " + a);
        assertNotEquals(a, b);
    }

    @Test
    @DisplayName("bind(null) 自动生成并绑定 traceId")
    void bindNullGenerates() {
        String bound = TraceContext.bind(null);
        assertNotNull(bound);
        assertFalse(bound.isBlank());
        assertEquals(bound, TraceContext.current());
    }

    @Test
    @DisplayName("bind(value) 复用透传的 traceId 并去除首尾空白")
    void bindReusesProvided() {
        String bound = TraceContext.bind("  upstream-trace  ");
        assertEquals("upstream-trace", bound);
        assertEquals("upstream-trace", TraceContext.current());
    }

    @Test
    @DisplayName("getOrCreate 在未绑定时生成、已绑定时复用")
    void getOrCreateBehavior() {
        assertNull(TraceContext.current());
        String created = TraceContext.getOrCreate();
        assertNotNull(created);
        assertEquals(created, TraceContext.getOrCreate());
    }

    @Test
    @DisplayName("clear 清除当前线程绑定")
    void clearRemovesBinding() {
        TraceContext.bind("t1");
        TraceContext.clear();
        assertNull(TraceContext.current());
    }
}
