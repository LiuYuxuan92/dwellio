package com.rental.platform.common.exception;

/**
 * 下游依赖不可用异常（HTTP 503，业务码段 6xxx）。
 *
 * <p>用于支付渠道、短信网关、电子签章等外部依赖在约定超时内无响应或明确返回不可用的场景；
 * 返回包含受影响功能名与建议重试时间的降级提示，已提交业务数据先行落库不丢失（需求 25.4）。</p>
 *
 * <p>Requirements: 25.2。</p>
 */
public class DependencyUnavailableException extends BusinessException {

    private static final long serialVersionUID = 1L;

    /**
     * @param message 包含受影响功能名与建议重试时间的降级提示
     */
    public DependencyUnavailableException(String message) {
        super(ErrorCode.DEPENDENCY_UNAVAILABLE, message);
    }

    /**
     * @param message 降级提示
     * @param cause   根因（如超时异常）
     */
    public DependencyUnavailableException(String message, Throwable cause) {
        super(ErrorCode.DEPENDENCY_UNAVAILABLE, message, cause);
    }
}
