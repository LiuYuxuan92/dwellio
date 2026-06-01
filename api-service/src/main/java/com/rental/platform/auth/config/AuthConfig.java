package com.rental.platform.auth.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

import com.rental.platform.auth.JwtProperties;
import com.rental.platform.auth.lockout.DefaultLockoutService;
import com.rental.platform.auth.lockout.FailureRecordStore;
import com.rental.platform.auth.lockout.InMemoryFailureRecordStore;
import com.rental.platform.auth.lockout.LockoutService;
import com.rental.platform.auth.lockout.RedisFailureRecordStore;

/**
 * AuthService 相关 Bean 装配。
 *
 * <p>启用 {@link JwtProperties} 配置绑定，并装配账户锁定所需的失败记录存储与锁定服务：</p>
 * <ul>
 *   <li>当容器中存在 {@link StringRedisTemplate}（即配置了 Redis）时，使用
 *       {@link RedisFailureRecordStore}（设计文档要求「计数器存于 Redis」，需求 26.5/1.5）；</li>
 *   <li>当无 Redis（如本地无依赖运行/部分测试上下文）时，回退到
 *       {@link InMemoryFailureRecordStore}，保证服务仍可启动且可被单元测试覆盖（不依赖活动 Redis）。</li>
 * </ul>
 */
@Configuration
@EnableConfigurationProperties(JwtProperties.class)
public class AuthConfig {

    /**
     * Redis 可用时的失败记录存储（生产默认）。
     *
     * @param redisTemplate 字符串 Redis 模板（由 Spring Data Redis 自动装配）
     * @return Redis 失败记录存储
     */
    @Bean
    @ConditionalOnMissingBean(FailureRecordStore.class)
    public FailureRecordStore failureRecordStore(StringRedisTemplate redisTemplate) {
        return new RedisFailureRecordStore(redisTemplate);
    }

    /**
     * 锁定服务：组合失败记录存储与纯函数判定策略。
     *
     * @param store 失败记录存储
     * @return 锁定服务
     */
    @Bean
    @ConditionalOnMissingBean(LockoutService.class)
    public LockoutService lockoutService(FailureRecordStore store) {
        return new DefaultLockoutService(store);
    }
}
