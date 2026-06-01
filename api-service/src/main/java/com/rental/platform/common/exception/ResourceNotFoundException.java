package com.rental.platform.common.exception;

/**
 * 资源不存在或无权访问异常（HTTP 404，业务码段 3xxx）。
 *
 * <p>用于房源已下架/不存在、订单不存在或无访问权限等场景；不返回任何资源字段（需求 2.5/11.3）。</p>
 *
 * <p>Requirements: 25.2。</p>
 */
public class ResourceNotFoundException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public ResourceNotFoundException() {
        super(ErrorCode.NOT_FOUND);
    }

    /**
     * @param message 可读提示信息
     */
    public ResourceNotFoundException(String message) {
        super(ErrorCode.NOT_FOUND, message);
    }
}
