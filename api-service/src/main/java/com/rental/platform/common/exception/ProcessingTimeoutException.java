package com.rental.platform.common.exception;

/**
 * 接口处理超时异常（HTTP 504，业务码段 6xxx）。
 *
 * <p>用于接口处理耗时超过约定阈值（&gt;5 秒）的场景；中止处理、返回超时提示并在慢请求日志中
 * 记录接口标识与耗时（需求 25.2）。</p>
 *
 * <p>Requirements: 25.2。</p>
 */
public class ProcessingTimeoutException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public ProcessingTimeoutException() {
        super(ErrorCode.GATEWAY_TIMEOUT);
    }

    /**
     * @param message 可读超时提示信息
     */
    public ProcessingTimeoutException(String message) {
        super(ErrorCode.GATEWAY_TIMEOUT, message);
    }
}
