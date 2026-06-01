/**
 * RBAC 权限缓存包。
 *
 * <p>提供「用户 → 已解析权限码集合」的缓存抽象（{@link com.rental.platform.auth.cache.PermissionCache}）
 * 及其基于 Redis + 全局版本号的实现（{@link com.rental.platform.auth.cache.RedisPermissionCache}），
 * 用于在权限变更后 5 秒内失效旧结果（需求 13.2/13.4）。缓存为可选依赖：无 Redis 时退化为直连数据库解析。</p>
 */
package com.rental.platform.auth.cache;
