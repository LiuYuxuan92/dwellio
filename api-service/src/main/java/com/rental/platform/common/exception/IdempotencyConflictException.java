package com.rental.platform.common.exception;

/**
 * 幂等冲突异常（HTTP 409，业务码段 4xxx）。
 *
 * <p>当携带相同 {@code Idempotency-Key} 的首次请求<b>仍在处理中</b>时，后续并发到达的重复请求抛出本异常，
 * 用于拒绝并发重复提交、保证业务动作不被重复执行（需求 25.3）。注意：与“已完成”重复请求不同——
 * 已完成的重复请求直接返回首次结果（HTTP 200），不抛出本异常。</p>
 *
 * <p>Requirements: 25.3。</p>
 */
public class IdempotencyConflictException extends BusinessException {

    private static final long serialVersionUID = 1L;

    /**
     * 使用错误码默认提示构造。
     */
    public IdempotencyConflictException() {
        super(ErrorCode.IDEMPOTENCY_CONFLICT);
    }

    /**
     * 使用自定义提示信息构造。
     *
     * @param message 可读提示信息
     */
    public IdempotencyConflictException(String message) {
        super(ErrorCode.IDEMPOTENCY_CONFLICT, message);
    }
}
