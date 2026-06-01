package com.rental.platform.usercenter.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * 实名认证请求体（需求 1.10/1.11）。
 *
 * <p>身份证 18 位合法格式与姓名一致性由服务层校验
 * （{@link com.rental.platform.usercenter.validation.UserCenterValidators} +
 * {@link com.rental.platform.usercenter.realname.IdentityVerifier}）。</p>
 *
 * @param tenantId 承租人 ID
 * @param name     真实姓名
 * @param idCard   身份证号（18 位）
 */
public record RealnameRequest(
        @NotNull(message = "承租人标识不能为空")
        Long tenantId,
        @NotBlank(message = "姓名不能为空")
        String name,
        @NotBlank(message = "身份证号不能为空")
        String idCard) {
}
