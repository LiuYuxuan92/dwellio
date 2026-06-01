package com.rental.platform.common.exception;

/**
 * 权限不足异常（HTTP 403，业务码段 2xxx）。
 *
 * <p>用于 RBAC 权限校验未通过、操作非本人归属资源等场景；拒绝请求且不执行接口任何操作
 * （需求 6.6/13.7）。</p>
 *
 * <p>Requirements: 25.2。</p>
 */
public class ForbiddenException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public ForbiddenException() {
        super(ErrorCode.FORBIDDEN);
    }

    /**
     * @param message 可读提示信息
     */
    public ForbiddenException(String message) {
        super(ErrorCode.FORBIDDEN, message);
    }
}
