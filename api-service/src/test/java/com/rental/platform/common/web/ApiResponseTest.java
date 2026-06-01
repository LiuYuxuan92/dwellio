package com.rental.platform.common.web;

import com.rental.platform.common.exception.ErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 统一响应包络 {@link ApiResponse} 与 traceId 生成单元测试。
 *
 * <p>验证本任务（1.2）的核心逻辑：成功/错误包络字段正确、错误码映射正确、traceId 被回填。</p>
 */
class ApiResponseTest {

    @AfterEach
    void tearDown() {
        // 避免测试间 MDC 串号
        TraceContext.clear();
    }

    @Test
    @DisplayName("success(data) 返回 code=0、message=ok、携带数据且带 traceId")
    void successWithData() {
        ApiResponse<String> resp = ApiResponse.success("payload");
        assertEquals(ApiResponse.SUCCESS_CODE, resp.getCode());
        assertEquals(ApiResponse.SUCCESS_MESSAGE, resp.getMessage());
        assertEquals("payload", resp.getData());
        assertNotNull(resp.getTraceId());
        assertFalse(resp.getTraceId().isBlank());
        assertTrue(resp.isSuccess());
    }

    @Test
    @DisplayName("success() 无数据时 data 为 null 且仍为成功")
    void successWithoutData() {
        ApiResponse<Void> resp = ApiResponse.success();
        assertEquals(0, resp.getCode());
        assertNull(resp.getData());
        assertTrue(resp.isSuccess());
    }

    @Test
    @DisplayName("error(errorCode) 使用错误码默认提示并映射业务码")
    void errorWithDefaultMessage() {
        ApiResponse<Void> resp = ApiResponse.error(ErrorCode.ILLEGAL_TRANSITION);
        assertEquals(ErrorCode.ILLEGAL_TRANSITION.getCode(), resp.getCode());
        assertEquals(ErrorCode.ILLEGAL_TRANSITION.getDefaultMessage(), resp.getMessage());
        assertNull(resp.getData());
        assertNotNull(resp.getTraceId());
        assertFalse(resp.isSuccess());
    }

    @Test
    @DisplayName("error(errorCode, message) 使用自定义提示")
    void errorWithCustomMessage() {
        ApiResponse<Void> resp = ApiResponse.error(ErrorCode.VALIDATION_FAILED, "手机号格式不合法");
        assertEquals(1000, resp.getCode());
        assertEquals("手机号格式不合法", resp.getMessage());
    }

    @Test
    @DisplayName("响应包络回填当前线程已绑定的 traceId")
    void reusesBoundTraceId() {
        String bound = TraceContext.bind("fixedtrace0001");
        ApiResponse<String> resp = ApiResponse.success("x");
        assertEquals(bound, resp.getTraceId());
        assertEquals("fixedtrace0001", resp.getTraceId());
    }
}
