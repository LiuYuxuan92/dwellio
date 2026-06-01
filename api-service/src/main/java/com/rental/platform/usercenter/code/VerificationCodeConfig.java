package com.rental.platform.usercenter.code;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * 短信验证码存储装配。
 *
 * <p>按运行环境选取 {@link VerificationCodeStore} 实现，保证「有 Redis 用 Redis、无 Redis 也能启动」
 * （与 {@code IdempotencyConfig}、{@code AuthConfig} 一致的策略）：</p>
 *
 * <ul>
 *   <li>存在 {@link StringRedisTemplate}（Spring Data Redis 自动装配，生产/集成环境）→ 优先使用
 *       {@link RedisVerificationCodeStore}，验证码键 TTL 由实现内部固定为 300 秒（需求 1.3/1.4），
 *       跨实例共享、自动过期；</li>
 *   <li>无 {@link StringRedisTemplate}（轻量本地启动 / 部分测试上下文）→ 兜底为
 *       {@link InMemoryVerificationCodeStore}，单进程内可用，惰性过期与 Redis TTL 语义一致。</li>
 * </ul>
 *
 * <p>所有 Bean 均以 {@code @ConditionalOnMissingBean} 保护，测试可通过自定义同类型 Bean 覆盖默认装配。</p>
 */
@Configuration
public class VerificationCodeConfig {

    /**
     * 生产首选：Redis 验证码存储（需要 {@link StringRedisTemplate}）。
     *
     * @param redisTemplate 字符串 Redis 模板
     * @return Redis 验证码存储
     */
    @Bean
    @ConditionalOnBean(StringRedisTemplate.class)
    @ConditionalOnMissingBean(VerificationCodeStore.class)
    public VerificationCodeStore redisVerificationCodeStore(StringRedisTemplate redisTemplate) {
        return new RedisVerificationCodeStore(redisTemplate);
    }

    /**
     * 兜底实现：内存验证码存储（无 Redis 时）。
     *
     * @return 内存验证码存储
     */
    @Bean
    @ConditionalOnMissingBean(VerificationCodeStore.class)
    public VerificationCodeStore inMemoryVerificationCodeStore() {
        return new InMemoryVerificationCodeStore();
    }
}
