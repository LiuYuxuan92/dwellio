package com.rental.platform.auth.lockout;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

import com.rental.platform.common.config.PlatformTimeConfig;

/**
 * {@link LockoutService} 默认实现。
 *
 * <p>组合三部分协作：</p>
 * <ol>
 *   <li>{@link FailureRecordStore}：持久化失败时间戳序列（生产用 Redis，测试用内存）；</li>
 *   <li>{@link LockoutPolicy}：纯函数判定（账户登录策略 + 验证码策略）；</li>
 *   <li>{@link Clock}：可注入时间源，便于测试以确定性时间断言（与 {@code AuditService} 一致的约定）。</li>
 * </ol>
 *
 * <p>键空间：账户登录使用 {@code login:<account>}，验证码使用 {@code code:<phone>}，
 * 二者隔离，互不影响。失败记录的保留时长取 {@code window + lockDuration}，保证锁定期内仍能
 * 读到触发锁定的那批失败时间戳，从而正确计算剩余时长；锁定期满后记录自动过期。</p>
 */
public class DefaultLockoutService implements LockoutService {

    /** 登录锁定键前缀。 */
    static final String LOGIN_PREFIX = "login:";

    /** 验证码锁定键前缀。 */
    static final String CODE_PREFIX = "code:";

    private final FailureRecordStore store;
    private final LockoutPolicy loginPolicy;
    private final LockoutPolicy codePolicy;
    private final Clock clock;

    /**
     * 生产构造器：使用默认策略（需求 26.5 / 1.5）与平台统一时区系统时钟。
     *
     * @param store 失败记录存储
     */
    public DefaultLockoutService(FailureRecordStore store) {
        this(store, LockoutPolicy.accountLogin(), LockoutPolicy.verificationCode(),
                Clock.system(PlatformTimeConfig.ZONE));
    }

    /**
     * 全参构造器（测试可注入固定时钟与自定义策略）。
     *
     * @param store       失败记录存储
     * @param loginPolicy 账户登录锁定策略
     * @param codePolicy  验证码锁定策略
     * @param clock       时间源
     */
    public DefaultLockoutService(FailureRecordStore store, LockoutPolicy loginPolicy,
                                 LockoutPolicy codePolicy, Clock clock) {
        this.store = Objects.requireNonNull(store, "store 不能为空");
        this.loginPolicy = Objects.requireNonNull(loginPolicy, "loginPolicy 不能为空");
        this.codePolicy = Objects.requireNonNull(codePolicy, "codePolicy 不能为空");
        this.clock = Objects.requireNonNull(clock, "clock 不能为空");
    }

    @Override
    public LockoutDecision recordLoginFailure(String account) {
        return recordFailure(LOGIN_PREFIX + requireKey(account), loginPolicy);
    }

    @Override
    public LockoutDecision recordCodeFailure(String phone) {
        return recordFailure(CODE_PREFIX + requireKey(phone), codePolicy);
    }

    @Override
    public LockoutDecision loginLockStatus(String account) {
        return status(LOGIN_PREFIX + requireKey(account), loginPolicy);
    }

    @Override
    public LockoutDecision codeLockStatus(String phone) {
        return status(CODE_PREFIX + requireKey(phone), codePolicy);
    }

    @Override
    public void resetLogin(String account) {
        store.clear(LOGIN_PREFIX + requireKey(account));
    }

    @Override
    public void resetCode(String phone) {
        store.clear(CODE_PREFIX + requireKey(phone));
    }

    /** 记录一次失败并返回最新判定。 */
    private LockoutDecision recordFailure(String key, LockoutPolicy policy) {
        Instant now = clock.instant();
        Duration retention = policy.window().plus(policy.lockDuration());
        store.append(key, now, retention);
        List<Instant> failures = store.list(key);
        return policy.decide(failures, now);
    }

    /** 读取当前判定（不记录新失败）。 */
    private LockoutDecision status(String key, LockoutPolicy policy) {
        Instant now = clock.instant();
        List<Instant> failures = store.list(key);
        return policy.decide(failures, now);
    }

    private static String requireKey(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("锁定键（账户/手机号）不能为空");
        }
        return raw;
    }
}
