package com.rental.platform.common.web;

import com.rental.platform.common.exception.BusinessPreconditionException;
import com.rental.platform.common.exception.DependencyUnavailableException;
import com.rental.platform.common.exception.ErrorCode;
import com.rental.platform.common.exception.ForbiddenException;
import com.rental.platform.common.exception.IllegalTransitionException;
import com.rental.platform.common.exception.ProcessingTimeoutException;
import com.rental.platform.common.exception.ResourceNotFoundException;
import com.rental.platform.common.exception.UnauthorizedException;
import com.rental.platform.common.exception.ValidationException;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 全局异常处理器 {@link GlobalExceptionHandler} 单元测试（MockMvc standalone）。
 *
 * <p>验证各类异常被映射为正确的 HTTP 状态、业务码段，并返回统一响应包络（含 traceId）。</p>
 */
class GlobalExceptionHandlerTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new ThrowingController())
                .setControllerAdvice(new GlobalExceptionHandler())
                // 注册 traceId 过滤器，验证 traceId 在响应包络中被回填
                .addFilters(new TraceIdFilter())
                .build();
    }

    @Test
    @DisplayName("ValidationException -> 400 + 业务码 1000")
    void validationException() throws Exception {
        mockMvc.perform(post("/_test/throw").param("type", "validation"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    @Test
    @DisplayName("UnauthorizedException -> 401 + 业务码 2000")
    void unauthorizedException() throws Exception {
        mockMvc.perform(post("/_test/throw").param("type", "unauthorized"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(2000));
    }

    @Test
    @DisplayName("ForbiddenException -> 403 + 业务码 2100")
    void forbiddenException() throws Exception {
        mockMvc.perform(post("/_test/throw").param("type", "forbidden"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(2100));
    }

    @Test
    @DisplayName("ResourceNotFoundException -> 404 + 业务码 3000")
    void notFoundException() throws Exception {
        mockMvc.perform(post("/_test/throw").param("type", "notfound"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(3000));
    }

    @Test
    @DisplayName("IllegalTransitionException -> 409 + 业务码 4000，且 message 含状态详情")
    void illegalTransitionException() throws Exception {
        mockMvc.perform(post("/_test/throw").param("type", "transition"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(4000))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("待支付")));
    }

    @Test
    @DisplayName("BusinessPreconditionException -> 422 + 业务码 5000")
    void preconditionException() throws Exception {
        mockMvc.perform(post("/_test/throw").param("type", "precondition"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value(5000));
    }

    @Test
    @DisplayName("DependencyUnavailableException -> 503 + 业务码 6000")
    void dependencyException() throws Exception {
        mockMvc.perform(post("/_test/throw").param("type", "dependency"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value(6000));
    }

    @Test
    @DisplayName("ProcessingTimeoutException -> 504 + 业务码 6500")
    void timeoutException() throws Exception {
        mockMvc.perform(post("/_test/throw").param("type", "timeout"))
                .andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.code").value(6500));
    }

    @Test
    @DisplayName("Spring Security AuthenticationException -> 401 + 业务码 2000")
    void springAuthenticationException() throws Exception {
        mockMvc.perform(post("/_test/throw").param("type", "spring-auth"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(2000));
    }

    @Test
    @DisplayName("Spring Security AccessDeniedException -> 403 + 业务码 2100")
    void springAccessDeniedException() throws Exception {
        mockMvc.perform(post("/_test/throw").param("type", "spring-denied"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(2100));
    }

    @Test
    @DisplayName("未预期异常 -> 500 + 业务码 9000")
    void unexpectedException() throws Exception {
        mockMvc.perform(post("/_test/throw").param("type", "boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value(9000));
    }

    @Test
    @DisplayName("@RequestBody 校验失败 -> 400 + 业务码 1000，message 含字段名")
    void methodArgumentNotValid() throws Exception {
        mockMvc.perform(post("/_test/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("name")));
    }

    @Test
    @DisplayName("响应头与包络均带 traceId")
    void traceIdPresent() throws Exception {
        mockMvc.perform(post("/_test/throw").param("type", "validation"))
                .andExpect(header().exists(TraceIdFilter.TRACE_ID_HEADER))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    /**
     * 仅用于测试的控制器：按 type 抛出不同异常。
     */
    @RestController
    static class ThrowingController {

        @PostMapping("/_test/throw")
        public ApiResponse<Void> throwByType(@RequestParam String type) {
            switch (type) {
                case "validation":
                    throw new ValidationException("价格区间无效：下限不得大于上限");
                case "unauthorized":
                    throw new UnauthorizedException();
                case "forbidden":
                    throw new ForbiddenException();
                case "notfound":
                    throw new ResourceNotFoundException();
                case "transition":
                    throw new IllegalTransitionException("待支付", "已完成");
                case "precondition":
                    throw new BusinessPreconditionException("退款金额超限");
                case "dependency":
                    throw new DependencyUnavailableException("支付渠道暂不可用，请稍后重试");
                case "timeout":
                    throw new ProcessingTimeoutException();
                case "spring-auth":
                    throw new StubAuthenticationException();
                case "spring-denied":
                    throw new AccessDeniedException("denied");
                default:
                    throw new RuntimeException("boom");
            }
        }

        @PostMapping("/_test/validate")
        public ApiResponse<Void> validate(@RequestBody @jakarta.validation.Valid Payload payload) {
            return ApiResponse.success();
        }
    }

    /**
     * 测试用请求体，含一个必填字段以触发 {@code MethodArgumentNotValidException}。
     */
    static class Payload {
        @NotBlank
        private String name;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }
    }

    /**
     * 测试用 AuthenticationException 具体实现（该类为抽象类）。
     */
    static class StubAuthenticationException extends AuthenticationException {
        StubAuthenticationException() {
            super("unauthenticated");
        }
    }
}
