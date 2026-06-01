package com.rental.platform.common.web;

import com.rental.platform.common.exception.BusinessException;
import com.rental.platform.common.exception.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.stream.Collectors;

/**
 * 全局异常处理器。
 *
 * <p>集中拦截全部控制器抛出的异常，按设计文档「Error Handling - 统一错误模型」映射为统一响应包络
 * {@link ApiResponse} 与对应 HTTP 状态：</p>
 *
 * <ul>
 *   <li>{@link BusinessException} 及其子类 —— 按其绑定的 {@link ErrorCode} 映射业务码段与 HTTP 状态。</li>
 *   <li>Spring 参数校验异常（{@link MethodArgumentNotValidException} / {@link BindException} /
 *       {@link ConstraintViolationException} / {@link MissingServletRequestParameterException} /
 *       {@link MethodArgumentTypeMismatchException} / {@link HttpMessageNotReadableException}）
 *       —— 统一映射为 400 + 1xxx（参数校验失败，需求 26.7/26.8）。</li>
 *   <li>Spring Security 鉴权/授权异常（{@link AuthenticationException} / {@link AccessDeniedException}）
 *       —— 分别映射为 401 / 403（需求 26.2/13.7）。</li>
 *   <li>兜底 {@link Exception} —— 映射为 500 + 9xxx，并记录异常日志与 traceId。</li>
 * </ul>
 *
 * <p>所有响应均带 traceId（由 {@link TraceIdFilter} 在请求入口绑定，此处经 {@link ApiResponse} 回填）。</p>
 *
 * <p>Requirements: 25.2。</p>
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * 处理全部业务异常：依据错误码映射 HTTP 状态与业务码。
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusinessException(BusinessException ex, HttpServletRequest request) {
        ErrorCode errorCode = ex.getErrorCode();
        // 5xx 级别记录为错误日志，4xx 级别记录为告警，便于区分系统问题与客户端问题
        if (errorCode.getHttpStatus().is5xxServerError()) {
            log.error("业务异常(5xx) [{}] {} -> code={}, msg={}",
                    request.getMethod(), request.getRequestURI(), ex.getCode(), ex.getMessage(), ex);
        } else {
            log.warn("业务异常 [{}] {} -> code={}, msg={}",
                    request.getMethod(), request.getRequestURI(), ex.getCode(), ex.getMessage());
        }
        return build(errorCode.getHttpStatus(), ApiResponse.error(errorCode, ex.getMessage()));
    }

    /**
     * 处理 {@code @RequestBody} 校验失败（400）。
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodArgumentNotValid(MethodArgumentNotValidException ex) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(GlobalExceptionHandler::formatFieldError)
                .collect(Collectors.joining("; "));
        return validationError(detail);
    }

    /**
     * 处理表单/对象绑定校验失败（400）。
     */
    @ExceptionHandler(BindException.class)
    public ResponseEntity<ApiResponse<Void>> handleBindException(BindException ex) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(GlobalExceptionHandler::formatFieldError)
                .collect(Collectors.joining("; "));
        return validationError(detail);
    }

    /**
     * 处理方法参数（{@code @RequestParam}/{@code @PathVariable}）级约束校验失败（400）。
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleConstraintViolation(ConstraintViolationException ex) {
        String detail = ex.getConstraintViolations().stream()
                .map(GlobalExceptionHandler::formatViolation)
                .collect(Collectors.joining("; "));
        return validationError(detail);
    }

    /**
     * 处理必填请求参数缺失（400）。
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResponse<Void>> handleMissingParam(MissingServletRequestParameterException ex) {
        return validationError(String.format("缺少必填参数：%s", ex.getParameterName()));
    }

    /**
     * 处理参数类型不匹配（400）。
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return validationError(String.format("参数[%s]类型不合法", ex.getName()));
    }

    /**
     * 处理请求体无法解析（如 JSON 格式错误，400）。
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleNotReadable(HttpMessageNotReadableException ex) {
        return validationError("请求体格式不合法或无法解析");
    }

    /**
     * 处理未认证异常（401）。
     */
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiResponse<Void>> handleAuthentication(AuthenticationException ex) {
        log.warn("未认证请求被拒绝：{}", ex.getMessage());
        return build(ErrorCode.UNAUTHORIZED.getHttpStatus(), ApiResponse.error(ErrorCode.UNAUTHORIZED));
    }

    /**
     * 处理权限不足异常（403）。
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> handleAccessDenied(AccessDeniedException ex) {
        log.warn("权限不足请求被拒绝：{}", ex.getMessage());
        return build(ErrorCode.FORBIDDEN.getHttpStatus(), ApiResponse.error(ErrorCode.FORBIDDEN));
    }

    /**
     * 兜底处理未预期异常（500）。
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("服务器内部错误 [{}] {}", request.getMethod(), request.getRequestURI(), ex);
        return build(ErrorCode.INTERNAL_ERROR.getHttpStatus(), ApiResponse.error(ErrorCode.INTERNAL_ERROR));
    }

    /**
     * 构造校验失败（400）响应：detail 为空时回退到默认提示。
     */
    private static ResponseEntity<ApiResponse<Void>> validationError(String detail) {
        String message = (detail == null || detail.isBlank())
                ? ErrorCode.VALIDATION_FAILED.getDefaultMessage()
                : detail;
        return build(ErrorCode.VALIDATION_FAILED.getHttpStatus(), ApiResponse.error(ErrorCode.VALIDATION_FAILED, message));
    }

    /**
     * 以指定 HTTP 状态封装统一响应包络。
     */
    private static ResponseEntity<ApiResponse<Void>> build(HttpStatus status, ApiResponse<Void> body) {
        return ResponseEntity.status(status).body(body);
    }

    /**
     * 格式化字段级校验错误为「字段：原因」。
     */
    private static String formatFieldError(FieldError fieldError) {
        return fieldError.getField() + "：" + fieldError.getDefaultMessage();
    }

    /**
     * 格式化方法参数级约束违反为「参数：原因」。
     */
    private static String formatViolation(ConstraintViolation<?> violation) {
        String path = violation.getPropertyPath() == null ? "" : violation.getPropertyPath().toString();
        return path + "：" + violation.getMessage();
    }
}
