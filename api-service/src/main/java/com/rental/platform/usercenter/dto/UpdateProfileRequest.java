package com.rental.platform.usercenter.dto;

import jakarta.validation.constraints.NotNull;

/**
 * 资料更新请求体（需求 1.6）。
 *
 * <p>昵称（1–20）、头像大小（≤5MB）、联系方式（11 位手机号）由服务层
 * {@link com.rental.platform.usercenter.validation.UserCenterValidators} 做权威校验。各字段均为可选：
 * 为 {@code null} 表示本次不更新该字段（部分更新语义）。</p>
 *
 * @param tenantId    承租人 ID
 * @param nickname    昵称（1–20 字符），{@code null} 表示不更新
 * @param avatarUrl   头像 URL，{@code null} 表示不更新
 * @param avatarBytes 头像字节数（用于 ≤5MB 校验），随 {@code avatarUrl} 一同提交；不更新头像时可为 {@code null}
 * @param contact     联系方式（11 位手机号），{@code null} 表示不更新
 */
public record UpdateProfileRequest(
        @NotNull(message = "承租人标识不能为空")
        Long tenantId,
        String nickname,
        String avatarUrl,
        Long avatarBytes,
        String contact) {
}
