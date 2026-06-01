/**
 * 写接口幂等组件包（common.idempotency）。
 *
 * <p>为所有写操作接口提供基于 {@code Idempotency-Key} 的幂等保障（需求 25.3，建议有效期 24h）：
 * 相同幂等键的重复写请求在有效期内仅产生一条业务记录，并返回与首次成功请求一致的结果。</p>
 *
 * <ul>
 *   <li>{@link com.rental.platform.common.idempotency.IdempotencyService} - 确定性核心去重逻辑（execute(key, supplier)）。</li>
 *   <li>{@link com.rental.platform.common.idempotency.IdempotencyStore} - 存储抽象。</li>
 *   <li>{@link com.rental.platform.common.idempotency.RedisIdempotencyStore} - Redis 实现（生产）。</li>
 *   <li>{@link com.rental.platform.common.idempotency.InMemoryIdempotencyStore} - 内存实现（测试 / 无 Redis 兜底）。</li>
 *   <li>{@link com.rental.platform.common.idempotency.IdempotencyRecord} - 幂等记录（执行中 / 已完成 + 结果）。</li>
 *   <li>{@link com.rental.platform.common.idempotency.IdempotencyConfig} - Spring 装配（Redis 优先、内存兜底）。</li>
 * </ul>
 *
 * <p>Requirements: 25.3。校验属性 Property 37（写接口幂等键保障）。</p>
 */
package com.rental.platform.common.idempotency;
