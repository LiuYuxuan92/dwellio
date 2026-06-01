package com.rental.platform.common.idempotency;

import java.time.Duration;

/**
 * 幂等存储抽象：以幂等键为粒度维护“执行中 / 已完成”状态与首次执行结果。
 *
 * <p>为写接口提供幂等保障的底层能力（需求 25.3）。提供两种实现：</p>
 * <ul>
 *   <li>{@link RedisIdempotencyStore} —— 生产实现，基于 Redis，键有效期内（默认 24h）跨实例共享、自动过期。</li>
 *   <li>{@link InMemoryIdempotencyStore} —— 测试实现，基于本地 {@code ConcurrentHashMap}，
 *       使单元/属性测试（Property 37 / task 3.12）无需依赖真实 Redis 即可验证幂等核心语义。</li>
 * </ul>
 *
 * <h2>核心语义（两实现必须一致）</h2>
 * <ol>
 *   <li>{@link #tryAcquire} 对某个尚未出现的键<b>原子地</b>占位为“执行中”并返回 {@code true}；
 *       当键已存在（执行中或已完成）时返回 {@code false}。该“仅首次成功”语义是幂等去重的基石。</li>
 *   <li>{@link #store} 将占位升级为“已完成”并保存首次结果。</li>
 *   <li>{@link #find} 读取当前记录（不存在返回 {@code null}）。</li>
 *   <li>{@link #release} 在首次执行失败时释放占位，允许后续相同键的请求重试（失败不应被幂等吞掉）。</li>
 * </ol>
 *
 * <p>所有键均应在有效期（TTL）后自动失效，超出有效期的相同键视为新请求。</p>
 */
public interface IdempotencyStore {

    /**
     * 原子地尝试为给定键占位为“执行中”。
     *
     * <p>当且仅当该键此前不存在（或已过期）时占位成功并返回 {@code true}；若键已存在
     * （无论执行中还是已完成）返回 {@code false}。此操作必须是原子的“不存在则写入”（如 Redis 的
     * {@code SET key value NX PX ttl}），以保证并发下仅有一个请求获得执行权。</p>
     *
     * @param key 幂等键，不可为空
     * @param ttl 占位的存活时长（有效期）
     * @return 占位成功（本次为首个请求）返回 {@code true}；键已存在返回 {@code false}
     */
    boolean tryAcquire(String key, Duration ttl);

    /**
     * 将给定键的记录升级为“已完成”并保存首次执行结果（沿用/刷新有效期）。
     *
     * @param key    幂等键，不可为空
     * @param result 首次成功执行的结果，可为 {@code null}
     * @param ttl    记录存活时长（有效期）
     */
    void store(String key, Object result, Duration ttl);

    /**
     * 查询给定键当前的幂等记录。
     *
     * @param key 幂等键，不可为空
     * @return 当前记录；不存在或已过期返回 {@code null}
     */
    IdempotencyRecord find(String key);

    /**
     * 释放给定键的占位（用于首次执行失败的回滚，使后续相同键请求可重试）。
     *
     * @param key 幂等键，不可为空
     */
    void release(String key);
}
