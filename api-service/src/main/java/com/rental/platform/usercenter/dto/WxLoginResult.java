package com.rental.platform.usercenter.dto;

/**
 * 微信授权登录结果（需求 1.1）。
 *
 * <p>包含签发的 7 天会话令牌、承租人脱敏资料，以及该账户是否为本次登录新建（便于前端区分首登引导）。</p>
 *
 * @param token       7 天有效期会话令牌（JWT）
 * @param profile     承租人脱敏资料视图
 * @param newlyCreated 本次登录是否新建账户（{@code true} 新建，{@code false} 返回既有账户）
 */
public record WxLoginResult(String token, TenantProfileView profile, boolean newlyCreated) {
}
