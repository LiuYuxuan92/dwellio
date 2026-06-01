package com.rental.platform.auth.lockout;

import java.time.Duration;

/**
 * 账户/验证码锁定服务。
 *
 * <p>对外提供登录失败计数与锁定判定的统一入口，封装"失败记录存储 + 纯函数判定策略"两部分：</p>
 * <ul>
 *   <li>{@link #recordLoginFailure(String)} / {@link #recordCodeFailure(String)}：记录一次失败；</li>
 *   <li>{@link #isLoginLocked(String)} / {@link #isCodeLocked(String)}：判定当前是否锁定；</li>
 *   <li>{@link #loginLockRemaining(String)} / {@link #codeLockRemaining(String)}：剩余锁定时长；</li>
 *   <li>{@link #resetLogin(String)} / {@link #resetCode(String)}：成功后清除失败计数。</li>
 * </ul>
 *
 * <p>规则（需求 26.5 / 1.5）：</p>
 * <ul>
 *   <li>账户登录：15 分钟滚动窗口内连续 5 次失败 → 锁定 15 分钟；</li>
 *   <li>验证码：10 分钟内连续 5 次错误 → 锁定 10 分钟。</li>
 * </ul>
 */
public interface LockoutService {

    /**
     * 记录一次账户登录失败。
     *
     * @param account 账户标识（如手机号、用户名）
     * @return 记录本次失败后的最新登录锁定判定
     */
    LockoutDecision recordLoginFailure(String account);

    /**
     * 记录一次验证码错误。
     *
     * @param phone 手机号
     * @return 记录本次错误后的最新验证码锁定判定
     */
    LockoutDecision recordCodeFailure(String phone);

    /**
     * 判定某账户当前是否处于登录锁定状态。
     *
     * @param account 账户标识
     * @return 登录锁定判定（含剩余时长）
     */
    LockoutDecision loginLockStatus(String account);

    /**
     * 判定某手机号当前是否处于验证码锁定状态。
     *
     * @param phone 手机号
     * @return 验证码锁定判定（含剩余时长）
     */
    LockoutDecision codeLockStatus(String phone);

    /**
     * @param account 账户标识
     * @return 当前是否登录锁定
     */
    default boolean isLoginLocked(String account) {
        return loginLockStatus(account).locked();
    }

    /**
     * @param phone 手机号
     * @return 当前是否验证码锁定
     */
    default boolean isCodeLocked(String phone) {
        return codeLockStatus(phone).locked();
    }

    /**
     * @param account 账户标识
     * @return 登录锁定剩余时长（未锁定时为 {@link Duration#ZERO}）
     */
    default Duration loginLockRemaining(String account) {
        return loginLockStatus(account).remaining();
    }

    /**
     * @param phone 手机号
     * @return 验证码锁定剩余时长（未锁定时为 {@link Duration#ZERO}）
     */
    default Duration codeLockRemaining(String phone) {
        return codeLockStatus(phone).remaining();
    }

    /**
     * 重置某账户的登录失败计数（登录成功或显式解锁时调用）。
     *
     * @param account 账户标识
     */
    void resetLogin(String account);

    /**
     * 重置某手机号的验证码错误计数（验证成功或显式解锁时调用）。
     *
     * @param phone 手机号
     */
    void resetCode(String phone);
}
