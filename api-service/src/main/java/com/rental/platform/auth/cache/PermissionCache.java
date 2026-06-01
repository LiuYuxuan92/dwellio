package com.rental.platform.auth.cache;

import java.util.Optional;
import java.util.Set;

/**
 * 用户有效权限缓存抽象。
 *
 * <p>缓存「用户 → 已解析权限码集合」，配合全局版本号实现权限变更后的快速失效，
 * 保证角色权限分配、用户-角色新增/撤销等变更在 5 秒内对后续请求生效（需求 13.2/13.4）。</p>
 *
 * <p>本接口被刻意抽象为可选依赖：当运行环境无可用 Redis 时，{@code RbacService} 不注入任何实现，
 * 直接退化为每次从数据库解析权限（始终读取最新状态，天然满足时效性），从而保证无 Redis 的
 * 单元测试环境也可编译、可运行。</p>
 */
public interface PermissionCache {

    /**
     * 读取用户已缓存的有效权限码集合。
     *
     * @param userType 用户类型（ADMIN/AGENT/TENANT）
     * @param userId   用户 ID
     * @return 命中则返回权限码集合（可能为空集，表示该用户无任何权限的已缓存结果）；未命中返回 {@link Optional#empty()}
     */
    Optional<Set<String>> get(String userType, long userId);

    /**
     * 写入用户的有效权限码集合（实现应设置不超过 5 秒的 TTL 作为兜底失效，呼应需求 13.2/13.4）。
     *
     * @param userType    用户类型
     * @param userId      用户 ID
     * @param permissions 已解析的权限码集合（不可为 {@code null}，可为空集）
     */
    void put(String userType, long userId, Set<String> permissions);

    /**
     * 失效全部缓存：在发生任一权限变更（角色权限分配、用户-角色新增/撤销）后调用，
     * 使所有此前缓存的解析结果对后续请求不可见，从而在 5 秒内反映最新权限（需求 13.2/13.4）。
     */
    void invalidateAll();
}
