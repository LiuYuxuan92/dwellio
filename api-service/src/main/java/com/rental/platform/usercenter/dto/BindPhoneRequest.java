package com.rental.platform.usercenter.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * 手机号绑定请求体（需求 1.3/1.4/1.5）。
 *
 * <p>仅做基础非空约束；手机号 11 位格式与验证码 6 位数字格式由
 * {@link com.rental.platform.usercenter.validation.UserCenterValidators} 在服务层做权威校验，
 * 以便统一返回业务错误码并保留承租人输入（需求 1.4）。</p>
 *
 * @param tenantId 承租人 ID（由认证上下文或显式传入）
 * @param phone    手机号（11 位）
 * @param code     短信验证码（6 位数字）
 */
public record BindPhoneRequest(
        @NotNull(message = "承租人标识不能为空")
        Long tenantId,
        @NotBlank(message = "手机号不能为空")
        String phone,
        @NotBlank(message = "验证码不能为空")
        String code) {
}
