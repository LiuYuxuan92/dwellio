package com.rental.platform.common.exception;

import org.springframework.http.HttpStatus;

/**
 * 业务异常基类。
 *
 * <p>所有领域异常的根类型，携带一个 {@link ErrorCode}（业务码 + HTTP 状态）与可读 {@code message}。
 * 全局异常处理器据此构造统一响应包络并设置 HTTP 状态。</p>
 *
 * <p>设计要点：业务异常是「受检语义、非受检类型」——继承 {@link RuntimeException} 以便在事务方法中
 * 触发回滚（Spring 默认对 RuntimeException 回滚），保证非法状态流转、前置条件不满足等场景「状态零变更」
 * （需求 21.3/21.4/22.7）。</p>
 *
 * <p>Requirements: 25.2。</p>
 */
public class BusinessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** 绑定的错误码（决定业务码段与 HTTP 状态）。 */
    private final ErrorCode errorCode;

    /**
     * 使用错误码默认提示信息构造。
     *
     * @param errorCode 错误码，不可为空
     */
    public BusinessException(ErrorCode errorCode) {
        this(errorCode, errorCode.getDefaultMessage());
    }

    /**
     * 使用自定义提示信息构造。
     *
     * @param errorCode 错误码，不可为空
     * @param message   可读提示信息
     */
    public BusinessException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    /**
     * 使用自定义提示信息与根因构造。
     *
     * @param errorCode 错误码，不可为空
     * @param message   可读提示信息
     * @param cause     根因异常
     */
    public BusinessException(ErrorCode errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    /** @return 绑定的错误码。 */
    public ErrorCode getErrorCode() {
        return errorCode;
    }

    /** @return 业务码。 */
    public int getCode() {
        return errorCode.getCode();
    }

    /** @return 对应 HTTP 状态。 */
    public HttpStatus getHttpStatus() {
        return errorCode.getHttpStatus();
    }
}
