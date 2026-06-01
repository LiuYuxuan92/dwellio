package com.rental.platform.common.idempotency;

import java.time.Duration;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.rental.platform.common.exception.IdempotencyConflictException;

/**
 * 写接口幂等服务：以 {@code Idempotency-Key} 为粒度保证“相同幂等键的重复写请求仅执行一次业务、
 * 重复请求返回与首次一致的结果”（需求 25.3）。
 *
 * <p>这是幂等保障的<b>确定性核心逻辑</b>，与具体传输层解耦，可被属性测试
 * <b>Property 37（写接口幂等键保障）</b>（task 3.12）直接驱动：对任意携带相同有效幂等键的重复请求序列，
 * 业务动作（{@code action}）至多被调用一次，且每次调用 {@link #execute} 返回的结果都与首次成功结果一致。</p>
 *
 * <h2>执行流程（{@link #execute}）</h2>
 * <ol>
 *   <li>幂等键为空 ⇒ 不做去重，直接执行业务（无幂等键的请求不在保障范围内）。</li>
 *   <li>{@link IdempotencyStore#tryAcquire 原子占位} 成功（首个请求）：执行业务动作；
 *       成功则 {@link IdempotencyStore#store 写入“已完成”+结果}；失败则 {@link IdempotencyStore#release 释放占位}
 *       并抛出原异常（失败可重试，不被幂等吞掉）。</li>
 *   <li>占位失败（键已存在）：
 *     <ul>
 *       <li>若已完成 ⇒ 直接返回存储的首次结果，<b>不</b>重复执行业务。</li>
 *       <li>若仍在执行中 ⇒ 视为重复并发请求，抛出 {@link IdempotencyConflictException}（由网关映射为可重试响应），
 *           确保业务动作不被并发重复执行。</li>
 *     </ul>
 *   </li>
 * </ol>
 *
 * <p>有效期默认 {@value #DEFAULT_TTL_HOURS} 小时（需求 25.3 建议 24h），可在调用时覆盖。</p>
 */
public class IdempotencyService {

    private static final Logger log = LoggerFactory.getLogger(IdempotencyService.class);

    /** 写接口幂等键请求头名称（需求 25.3，设计文档约定）。 */
    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

    /** 默认幂等键有效期（小时）。 */
    public static final long DEFAULT_TTL_HOURS = 24;

    /** 默认幂等键有效期。 */
    public static final Duration DEFAULT_TTL = Duration.ofHours(DEFAULT_TTL_HOURS);

    private final IdempotencyStore store;

    /**
     * @param store 幂等存储实现（Redis 或内存），不可为空
     */
    public IdempotencyService(IdempotencyStore store) {
        if (store == null) {
            throw new IllegalArgumentException("IdempotencyStore 不能为空");
        }
        this.store = store;
    }

    /**
     * 以默认有效期（24h）执行幂等写操作。
     *
     * @param idempotencyKey 幂等键（来自 {@code Idempotency-Key} 头），为空则不做去重直接执行
     * @param action         业务动作（首次执行时调用），其结果会被缓存供重复请求返回
     * @param <T>            结果类型
     * @return 首次成功执行的结果（重复请求返回同一结果）
     */
    public <T> T execute(String idempotencyKey, Supplier<T> action) {
        return execute(idempotencyKey, action, DEFAULT_TTL);
    }

    /**
     * 执行幂等写操作。
     *
     * @param idempotencyKey 幂等键（来自 {@code Idempotency-Key} 头），为空则不做去重直接执行
     * @param action         业务动作（首次执行时调用），其结果会被缓存供重复请求返回
     * @param ttl            幂等键有效期
     * @param <T>            结果类型
     * @return 首次成功执行的结果（重复请求返回同一结果）
     * @throws IdempotencyConflictException 当相同幂等键的首次请求仍在执行中（并发重复请求）
     */
    @SuppressWarnings("unchecked")
    public <T> T execute(String idempotencyKey, Supplier<T> action, Duration ttl) {
        if (action == null) {
            throw new IllegalArgumentException("业务动作不能为空");
        }
        // 无幂等键：不在幂等保障范围内，直接执行
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return action.get();
        }
        String key = idempotencyKey.trim();

        boolean acquired = store.tryAcquire(key, ttl);
        if (acquired) {
            // 首个请求：执行业务并缓存结果；失败则释放占位以允许重试
            try {
                T result = action.get();
                store.store(key, result, ttl);
                return result;
            } catch (RuntimeException ex) {
                store.release(key);
                throw ex;
            }
        }

        // 占位失败：键已存在（已完成或执行中）
        IdempotencyRecord record = store.find(key);
        if (record != null && record.isCompleted()) {
            log.debug("幂等命中：键[{}]已处理，返回首次结果，不重复执行业务", key);
            return (T) record.getResult();
        }
        // 仍在执行中（或刚被释放/过期的竞态）：判定为并发重复请求，拒绝重复执行
        throw new IdempotencyConflictException(
                String.format("幂等键[%s]对应的请求正在处理中，请勿重复提交", key));
    }
}
