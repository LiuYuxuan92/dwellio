package com.rental.platform.common.exception;

/**
 * 未认证异常（HTTP 401，业务码段 2xxx）。
 *
 * <p>用于令牌缺失、签名无效或已过期的场景；拒绝请求且不返回任何受保护资源数据（需求 26.2）。</p>
 *
 * <p>Requirements: 25.2。</p>
 */
public class UnauthorizedException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public UnauthorizedException() {
        super(ErrorCode.UNAUTHORIZED);
    }

    /**
     * @param message 可读提示信息
     */
    public UnauthorizedException(String message) {
        super(ErrorCode.UNAUTHORIZED, message);
    }
}
