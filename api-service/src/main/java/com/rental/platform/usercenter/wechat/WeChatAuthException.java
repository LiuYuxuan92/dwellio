package com.rental.platform.usercenter.wechat;

import com.rental.platform.common.exception.BusinessException;
import com.rental.platform.common.exception.ErrorCode;

/**
 * 微信授权登录失败异常（需求 1.2）。
 *
 * <p>当微信授权码为空白或无效（兑换 {@code openid} 失败、承租人拒绝授权）时抛出。服务层据此返回
 * 错误码与提示信息，并保证<b>不创建账户、不签发会话令牌</b>。</p>
 *
 * <p>映射为业务前置条件不满足（HTTP 422，业务码段 5xxx）：授权码本身格式可接受但语义上无法完成授权。</p>
 */
public class WeChatAuthException extends BusinessException {

    private static final long serialVersionUID = 1L;

    /**
     * @param message 指明授权失败原因的可读信息
     */
    public WeChatAuthException(String message) {
        super(ErrorCode.BUSINESS_PRECONDITION, message);
    }
}
