package com.rental.platform.usercenter.code;

/**
 * 短信验证码存储抽象：以手机号为键，保存已下发验证码及其发送时刻，并在 300 秒后自动失效（需求 1.3/1.4）。
 *
 * <p>提供两种实现，保证"有 Redis 用 Redis、无 Redis 也能运行与测试"（设计「Testing Strategy」）：</p>
 * <ul>
 *   <li>{@link RedisVerificationCodeStore} —— 生产实现，基于 Spring Data Redis，键 TTL = 300 秒，跨实例共享、自动过期；</li>
 *   <li>{@link InMemoryVerificationCodeStore} —— 测试/无 Redis 实现，基于本地映射 + 可注入时间源，确定性模拟 TTL。</li>
 * </ul>
 *
 * <p>安全约束：验证码为敏感凭证，实现<b>不得</b>记录验证码明文到日志，调用方<b>不得</b>将其回显到响应。</p>
 */
public interface VerificationCodeStore {

    /**
     * 保存（或覆盖）某手机号的验证码，并设定 300 秒有效期。
     *
     * @param phone 手机号（11 位），不能为空
     * @param code  验证码记录（含明文与发送时刻），不能为空
     */
    void save(String phone, VerificationCode code);

    /**
     * 读取某手机号当前有效的验证码记录。
     *
     * @param phone 手机号，不能为空
     * @return 当前未过期的验证码记录；不存在或已过期返回 {@code null}
     */
    VerificationCode find(String phone);

    /**
     * 清除某手机号的验证码（验证成功或显式作废后调用，防止重放）。
     *
     * @param phone 手机号，不能为空
     */
    void clear(String phone);
}
