package com.rental.platform.common.exception;

/**
 * 参数校验异常（HTTP 400，业务码段 1xxx）。
 *
 * <p>用于外部输入格式/长度校验失败、价格区间无效、关键字长度无效等场景，校验失败立即拒绝、
 * 不进入业务层（需求 2.9/2.10/6.2/26.7/26.8）。</p>
 *
 * <p>Requirements: 25.2。</p>
 */
public class ValidationException extends BusinessException {

    private static final long serialVersionUID = 1L;

    /**
     * @param message 指明失败字段或原因的可读信息
     */
    public ValidationException(String message) {
        super(ErrorCode.VALIDATION_FAILED, message);
    }
}
