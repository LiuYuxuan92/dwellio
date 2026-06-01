package com.rental.platform.common.exception;

/**
 * 业务前置条件不满足异常（HTTP 422，业务码段 5xxx）。
 *
 * <p>用于退款条件不满足/退款金额超限、佣金已被占用、佣金计算条件不满足等场景；拒绝并说明原因
 * （需求 4.10/16.5/19.6）。</p>
 *
 * <p>Requirements: 25.2。</p>
 */
public class BusinessPreconditionException extends BusinessException {

    private static final long serialVersionUID = 1L;

    /**
     * @param message 指明前置条件未满足的可读信息
     */
    public BusinessPreconditionException(String message) {
        super(ErrorCode.BUSINESS_PRECONDITION, message);
    }
}
