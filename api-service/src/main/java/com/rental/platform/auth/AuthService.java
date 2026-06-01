package com.rental.platform.auth;

import java.time.Duration;
import java.util.Objects;

import org.springframework.stereotype.Service;

import com.rental.platform.auth.lockout.LockoutDecision;
import com.rental.platform.auth.lockout.LockoutService;
import com.rental.platform.common.exception.UnauthorizedException;

import io.jsonwebtoken.Claims;

/**
 * 鉴权服务门面（AuthService）。
 *
 * <p>聚合令牌校验（{@link JwtService}）与账户/验证码锁定（{@link LockoutService}），对网关与登录流程
 * 暴露统一入口（设计文档「1. AuthService」）。本任务（3.4）聚焦令牌与锁定两类基础能力：</p>
 * <ul>
 *   <li>令牌：{@link #verify(String)} / {@link #issueTenantToken(Long)}（需求 26.1/26.2/1.1）；</li>
 *   <li>登录锁定：{@link #ensureLoginAllowed(String)} / {@link #recordLoginFailure(String)} /
 *       {@link #resetLoginFailures(String)}（需求 26.5）；</li>
 *   <li>验证码锁定：{@link #ensureCodeVerifyAllowed(String)} / {@link #recordCodeFailure(String)} /
 *       {@link #resetCodeFailures(String)}（需求 1.5）。</li>
 * </ul>
 *
 * <p>真实登录端点（如微信登录、手机号绑定）的完整编排在后续任务（5.1 等）实现；本服务提供其依赖的
 * 令牌与锁定原语。RBAC 权限判定在任务 3.6 另行补充。</p>
 */
@Service
public class AuthService {

    private final JwtService jwtService;
    private final LockoutService lockoutService;

    /**
     * @param jwtService     JWT 令牌服务
     * @param lockoutService 锁定服务
     */
    public AuthService(JwtService jwtService, LockoutService lockoutService) {
        this.jwtService = Objects.requireNonNull(jwtService, "jwtService 不能为空");
        this.lockoutService = Objects.requireNonNull(lockoutService, "lockoutService 不能为空");
    }

    // ------------------------------------------------------------------
    // 令牌（需求 26.1 / 26.2 / 1.1）
    // ------------------------------------------------------------------

    /**
     * 校验受保护接口请求携带的会话令牌（需求 26.1/26.2）。
     *
     * @param token 会话令牌
     * @return 校验通过的声明集合
     * @throws UnauthorizedException 当令牌缺失、签名无效或已过期时（映射 HTTP 401）
     */
    public Claims verify(String token) {
        return jwtService.parse(token);
    }

    /**
     * 判断令牌是否有效（签名有效且未过期），不抛异常。
     *
     * @param token 会话令牌
     * @return 有效返回 {@code true}
     */
    public boolean isTokenValid(String token) {
        return jwtService.isValid(token);
    }

    /**
     * 为承租人签发 7 天会话令牌（需求 1.1）。
     *
     * @param tenantId 承租人账户 ID
     * @return 已签名的 JWT
     */
    public String issueTenantToken(Long tenantId) {
        return jwtService.issueTenantToken(tenantId);
    }

    // ------------------------------------------------------------------
    // 登录锁定（需求 26.5）
    // ------------------------------------------------------------------

    /**
     * 在执行登录校验前确认该账户未被锁定（需求 26.5）。
     *
     * @param account 账户标识
     * @throws UnauthorizedException 当账户处于锁定期内（提示剩余锁定时长）
     */
    public void ensureLoginAllowed(String account) {
        LockoutDecision decision = lockoutService.loginLockStatus(account);
        if (decision.locked()) {
            throw new UnauthorizedException(
                    "账户已被锁定，请于 " + decision.remainingSeconds() + " 秒后重试");
        }
    }

    /**
     * 记录一次登录失败，返回记录后的锁定判定（需求 26.5）。
     *
     * @param account 账户标识
     * @return 最新登录锁定判定
     */
    public LockoutDecision recordLoginFailure(String account) {
        return lockoutService.recordLoginFailure(account);
    }

    /**
     * 登录成功后重置该账户的失败计数（需求 26.5）。
     *
     * @param account 账户标识
     */
    public void resetLoginFailures(String account) {
        lockoutService.resetLogin(account);
    }

    /**
     * @param account 账户标识
     * @return 当前登录锁定剩余时长（未锁定为 {@link Duration#ZERO}）
     */
    public Duration loginLockRemaining(String account) {
        return lockoutService.loginLockRemaining(account);
    }

    // ------------------------------------------------------------------
    // 验证码锁定（需求 1.5）
    // ------------------------------------------------------------------

    /**
     * 在校验短信验证码前确认该手机号未被锁定（需求 1.5）。
     *
     * @param phone 手机号
     * @throws UnauthorizedException 当验证码校验处于锁定期内（提示剩余锁定时长）
     */
    public void ensureCodeVerifyAllowed(String phone) {
        LockoutDecision decision = lockoutService.codeLockStatus(phone);
        if (decision.locked()) {
            throw new UnauthorizedException(
                    "验证码校验已被锁定，请于 " + decision.remainingSeconds() + " 秒后重试");
        }
    }

    /**
     * 记录一次验证码错误，返回记录后的锁定判定（需求 1.5）。
     *
     * @param phone 手机号
     * @return 最新验证码锁定判定
     */
    public LockoutDecision recordCodeFailure(String phone) {
        return lockoutService.recordCodeFailure(phone);
    }

    /**
     * 验证码校验成功后重置该手机号的错误计数（需求 1.5）。
     *
     * @param phone 手机号
     */
    public void resetCodeFailures(String phone) {
        lockoutService.resetCode(phone);
    }

    /**
     * @param phone 手机号
     * @return 当前验证码锁定剩余时长（未锁定为 {@link Duration#ZERO}）
     */
    public Duration codeLockRemaining(String phone) {
        return lockoutService.codeLockRemaining(phone);
    }
}
