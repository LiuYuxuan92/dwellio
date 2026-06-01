package com.rental.platform.auth;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link RbacDecision} 纯函数示例与边界单元测试（任务 3.6）。
 *
 * <p>验证「用户有效权限 = 所属角色权限集合之并集」「判定当且仅当并集包含该权限码」的具体场景
 * 与边界（空角色、空映射、null、多角色权限叠加）。全量输入空间的一致性不变量由属性测试任务 3.7
 * （Property 20）覆盖。</p>
 */
class RbacDecisionTest {

    @Test
    void isGranted_singleRoleHasPermission() {
        Map<Long, Set<String>> map = Map.of(1L, Set.of("listing:read", "listing:write"));
        assertTrue(RbacDecision.isGranted(Set.of(1L), map, "listing:read"));
        assertTrue(RbacDecision.isGranted(Set.of(1L), map, "listing:write"));
    }

    @Test
    void isGranted_permissionNotHeld_returnsFalse() {
        Map<Long, Set<String>> map = Map.of(1L, Set.of("listing:read"));
        assertFalse(RbacDecision.isGranted(Set.of(1L), map, "order:approve"));
    }

    @Test
    void isGranted_unionAcrossMultipleRoles() {
        Map<Long, Set<String>> map = Map.of(
                1L, Set.of("listing:read"),
                2L, Set.of("order:approve"));
        // 用户同时拥有两个角色 -> 权限为并集
        assertTrue(RbacDecision.isGranted(Set.of(1L, 2L), map, "listing:read"));
        assertTrue(RbacDecision.isGranted(Set.of(1L, 2L), map, "order:approve"));
        // 仅持有角色 1 时不具备角色 2 的权限
        assertFalse(RbacDecision.isGranted(Set.of(1L), map, "order:approve"));
    }

    @Test
    void isGranted_roleWithoutMappingEntry_returnsFalse() {
        Map<Long, Set<String>> map = Map.of(1L, Set.of("listing:read"));
        // 用户持有角色 99，但映射中无该角色 -> 无任何权限
        assertFalse(RbacDecision.isGranted(Set.of(99L), map, "listing:read"));
    }

    @Test
    void isGranted_emptyOrNullInputs_returnFalse() {
        Map<Long, Set<String>> map = Map.of(1L, Set.of("p"));
        assertFalse(RbacDecision.isGranted(Collections.emptySet(), map, "p"));
        assertFalse(RbacDecision.isGranted(null, map, "p"));
        assertFalse(RbacDecision.isGranted(Set.of(1L), null, "p"));
        assertFalse(RbacDecision.isGranted(Set.of(1L), map, null));
    }

    @Test
    void resolvePermissions_returnsUnion() {
        Map<Long, Set<String>> map = Map.of(
                1L, Set.of("a", "b"),
                2L, Set.of("b", "c"));
        assertEquals(Set.of("a", "b", "c"),
                RbacDecision.resolvePermissions(Set.of(1L, 2L), map));
    }

    @Test
    void resolvePermissions_emptyWhenNoRoles() {
        Map<Long, Set<String>> map = Map.of(1L, Set.of("a"));
        assertTrue(RbacDecision.resolvePermissions(Collections.emptySet(), map).isEmpty());
        assertTrue(RbacDecision.resolvePermissions(null, map).isEmpty());
        assertTrue(RbacDecision.resolvePermissions(Set.of(1L), null).isEmpty());
    }

    @Test
    void resolvePermissions_consistentWithIsGranted() {
        Map<Long, Set<String>> map = Map.of(
                1L, Set.of("a", "b"),
                2L, Set.of("c"));
        Set<Long> roles = Set.of(1L, 2L);
        Set<String> resolved = RbacDecision.resolvePermissions(roles, map);
        // isGranted 与 resolvePermissions.contains 一致
        for (String p : new String[]{"a", "b", "c", "d"}) {
            assertEquals(resolved.contains(p), RbacDecision.isGranted(roles, map, p),
                    "isGranted 应与 resolvePermissions().contains 一致: " + p);
        }
    }
}
