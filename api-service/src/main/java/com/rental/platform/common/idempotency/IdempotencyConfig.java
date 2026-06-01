package com.rental.platform.common.idempotency;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;

/**
 * 幂等组件装配。
 *
 * <p>按运行环境装配幂等存储（需求 25.3），保证“有 Redis 用 Redis、无 Redis 也能启动”：</p>
 * <ul>
 *   <li>当容器中存在 {@link RedisConnectionFactory}（生产/集成环境，Spring Data Redis 自动装配）时，
 *       提供 {@code RedisTemplate<String, Object>}（键 String 序列化、值 JSON 序列化并内嵌类型信息）
 *       与 {@link RedisIdempotencyStore}。</li>
 *   <li>当无 {@link RedisConnectionFactory}（未引入/禁用 Redis 的轻量环境、纯逻辑测试）时，回退到
 *       {@link InMemoryIdempotencyStore}，保证应用仍可启动且幂等核心逻辑可用。</li>
 * </ul>
 *
 * <p>注：所有 Bean 均以 {@code @ConditionalOnMissingBean} 保护，测试可通过自定义同类型 Bean 覆盖默认装配。</p>
 */
@Configuration
public class IdempotencyConfig {

    /** 幂等专用 RedisTemplate 的 Bean 名称。 */
    public static final String REDIS_TEMPLATE_BEAN = "idempotencyRedisTemplate";

    /**
     * 幂等专用 RedisTemplate：键 String、值 JSON（内嵌 {@code @class} 类型信息，
     * 以便 {@link IdempotencyRecord} 的多态 result 字段可正确反序列化）。仅在存在 Redis 连接工厂时装配。
     *
     * @param connectionFactory Redis 连接工厂（由 Spring Data Redis 自动装配提供）
     * @return 配置完成的 RedisTemplate
     */
    @Bean(REDIS_TEMPLATE_BEAN)
    @ConditionalOnBean(RedisConnectionFactory.class)
    @ConditionalOnMissingBean(name = REDIS_TEMPLATE_BEAN)
    public RedisTemplate<String, Object> idempotencyRedisTemplate(RedisConnectionFactory connectionFactory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);
        StringRedisSerializer keySerializer = new StringRedisSerializer();
        GenericJackson2JsonRedisSerializer valueSerializer = new GenericJackson2JsonRedisSerializer();
        template.setKeySerializer(keySerializer);
        template.setHashKeySerializer(keySerializer);
        template.setValueSerializer(valueSerializer);
        template.setHashValueSerializer(valueSerializer);
        template.afterPropertiesSet();
        return template;
    }

    /**
     * Redis 幂等存储：当存在幂等 RedisTemplate 时装配为首选实现。
     *
     * @param idempotencyRedisTemplate 幂等专用 RedisTemplate
     * @return Redis 幂等存储
     */
    @Bean
    @ConditionalOnBean(name = REDIS_TEMPLATE_BEAN)
    @ConditionalOnMissingBean(IdempotencyStore.class)
    public IdempotencyStore redisIdempotencyStore(RedisTemplate<String, Object> idempotencyRedisTemplate) {
        return new RedisIdempotencyStore(idempotencyRedisTemplate);
    }

    /**
     * 内存幂等存储：仅当容器中尚无任何 {@link IdempotencyStore}（即无 Redis）时作为兜底装配，
     * 保证应用在无 Redis 环境下仍可启动并提供幂等能力。
     *
     * @return 内存幂等存储
     */
    @Bean
    @ConditionalOnMissingBean(IdempotencyStore.class)
    public IdempotencyStore inMemoryIdempotencyStore() {
        return new InMemoryIdempotencyStore();
    }

    /**
     * 幂等服务（确定性核心去重逻辑）。
     *
     * @param idempotencyStore 幂等存储（Redis 或内存兜底）
     * @return 幂等服务
     */
    @Bean
    @ConditionalOnMissingBean(IdempotencyService.class)
    public IdempotencyService idempotencyService(IdempotencyStore idempotencyStore) {
        return new IdempotencyService(idempotencyStore);
    }
}
