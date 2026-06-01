package com.rental.platform.usercenter.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 微信授权登录请求体（需求 1.1/1.2）。
 *
 * @param code 微信授权登录码（{@code wx.login} 返回的临时 code）
 */
public record WxLoginRequest(
        @NotBlank(message = "微信授权码不能为空")
        @Size(max = 512, message = "微信授权码长度超出上限")
        String code) {
}
