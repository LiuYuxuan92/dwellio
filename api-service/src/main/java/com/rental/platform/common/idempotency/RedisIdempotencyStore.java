package com.rental.platform.common.idempotency;

import java.time.Duration;

import org.springframework.data.redis.core.RedisTemplate;

/**
 * 基于 Redis 的幂等存储实现（生产用）。
 *
 * <p>以 Redis 作为跨实例共享、可自动过期的幂等键存储（需求 25.3 建议有效期 24h）。键统一加
 * {@value #KEY_PREFIX} 前缀进行命名空间隔离，值为 {@link IdempotencyRecord}，由注入的
 * {@link RedisTemplate} 配套序列化器进行序列化。</p>
 *
 * <h2>原子占位</h2>
 * <p>{@link #tryAcquire} 使用 {@code opsForValue().setIfAbsent(key, value, ttl)}，对应 Redis
 * 原子命令 {@code SET key value NX PX ttl}，保证并发下仅首个请求占位成功，是幂等去重的关键。</p>
 *
 * <h2>失败重试</h2>
 * <p>首次执行抛异常时调用 {@link #release} 删除占位键，使后续相同幂等键的请求可重新执行
 * （避免把“执行失败”错误地当作“已处理”而永久吞掉）。{@link #store} 在成功后写入“已完成”记录及结果，
 * 供重复请求返回与首次一致的结果。</p>
 *
 * <p>本实现无可变状态，作为单例 Bean 线程安全。</p>
 */
public class RedisIdempotencyStore implements IdempotencyStore {

    /** Redis 键前缀（命名空间隔离）。 */
    public static final String KEY_PREFIX = "idem:";

    private final RedisTemplate<String, Object> redisTemplate;

    /**
     * @param redisTemplate 配置了合适序列化器的 RedisTemplate，不可为空
     */
    public RedisIdempotencyStore(RedisTemplate<String, Object> redisTemplate) {
        if (redisTemplate == null) {
            throw new IllegalArgumentException("redisTemplate 不能为空");
        }
        this.redisTemplate = redisTemplate;
    }

    @Override
    public boolean tryAcquire(String key, Duration ttl) {
        Boolean acquired = redisTemplate.opsForValue()
                .setIfAbsent(redisKey(key), IdempotencyRecord.inProgress(), ttl);
        return Boolean.TRUE.equals(acquired);
    }

    @Override
    public void store(String key, Object result, Duration ttl) {
        redisTemplate.opsForValue()
                .set(redisKey(key), IdempotencyRecord.completed(result), ttl);
    }

    @Override
    public IdempotencyRecord find(String key) {
        Object value = redisTemplate.opsForValue().get(redisKey(key));
        if (value == null) {
            return null;
        }
        if (value instanceof IdempotencyRecord record) {
            return record;
        }
        // 序列化器返回了非预期类型时，保守按“执行中”处理，避免误判为已完成而返回错误结果
        return IdempotencyRecord.inProgress();
    }

    @Override
    public void release(String key) {
        redisTemplate.delete(redisKey(key));
    }

    /**
     * 拼接带前缀的 Redis 键。
     *
     * @param key 业务幂等键
     * @return 带 {@value #KEY_PREFIX} 前缀的 Redis 键
     */
    private static String redisKey(String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("幂等键不能为空");
        }
        return KEY_PREFIX + key;
    }
}
