package com.rental.platform.auth;

import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * RBAC 权限判定纯函数。
 *
 * <p>本类不依赖任何数据库、缓存或 Spring 容器，仅基于「用户所属角色集合」与「角色→权限集合映射」
 * 计算用户的有效权限并判定是否具备某一权限码。将判定逻辑与数据访问彻底解耦，使其可被
 * 属性测试（Property 20：RBAC 权限判定一致性，任务 3.7）以纯函数方式直接驱动，
 * 无需真实 DB/Redis。</p>
 *
 * <p>核心语义（需求 13.2/13.3/13.4）：用户有效权限 = 其所属全部角色的权限集合之并集；
 * 当且仅当某一权限码落在该并集中时判定为「具备」。权限被分配或撤销后，只要传入的角色→权限
 * 映射或用户角色集合反映了最新状态，判定结果即与最新权限一致。</p>
 */
public final class RbacDecision {

    private RbacDecision() {
    }

    /**
     * 解析用户的有效权限集合：用户所属全部角色的权限集合之并集。
     *
     * @param userRoles         用户所属角色 ID 集合（可为 {@code null} 或空，视为无任何角色）
     * @param rolePermissionMap 角色 ID → 该角色权限码集合 的映射（可为 {@code null}）
     * @return 用户有效权限码集合（不可变视图所承载内容的新建集合；永不为 {@code null}）
     */
    public static Set<String> resolvePermissions(Set<Long> userRoles,
                                                 Map<Long, Set<String>> rolePermissionMap) {
        if (userRoles == null || userRoles.isEmpty() || rolePermissionMap == null) {
            return Collections.emptySet();
        }
        Set<String> resolved = new HashSet<>();
        for (Long roleId : userRoles) {
            Set<String> perms = rolePermissionMap.get(roleId);
            if (perms != null) {
                resolved.addAll(perms);
            }
        }
        return resolved;
    }

    /**
     * 判定用户是否具备某一权限码。
     *
     * <p>等价于 {@code resolvePermissions(userRoles, rolePermissionMap).contains(permission)}，
     * 但以短路遍历实现，命中即返回，避免构造完整并集，满足 ≤1s 的判定时延（需求 13.3）。</p>
     *
     * @param userRoles         用户所属角色 ID 集合
     * @param rolePermissionMap 角色 ID → 权限码集合 的映射
     * @param permission        待判定的权限码
     * @return 当且仅当用户某一所属角色具备该权限码时返回 {@code true}
     */
    public static boolean isGranted(Set<Long> userRoles,
                                    Map<Long, Set<String>> rolePermissionMap,
                                    String permission) {
        if (permission == null || userRoles == null || userRoles.isEmpty() || rolePermissionMap == null) {
            return false;
        }
        for (Long roleId : userRoles) {
            Set<String> perms = rolePermissionMap.get(roleId);
            if (perms != null && perms.contains(permission)) {
                return true;
            }
        }
        return false;
    }
}
