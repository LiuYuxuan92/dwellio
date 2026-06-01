package com.rental.platform.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Assume;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * {@link RbacDecision} 的属性测试：RBAC 权限判定一致性（任务 3.7）。
 *
 * <p>对应设计文档正确性属性 <b>Property 20（RBAC 权限判定一致性）</b>，校验需求 13.2/13.3/13.4：
 * 对任意「用户-角色-权限」配置矩阵，权限判定放行某权限码当且仅当该用户所属角色集合（之并集）
 * 具备该权限；且权限被分配或撤销后，后续判定结果与最新矩阵保持一致。</p>
 *
 * <p>测试以纯函数方式直接驱动 {@link RbacDecision}，无需真实 DB/Redis/Spring 容器。
 * 关键的「放行当且仅当具备」断言使用<b>独立计算的并集</b>作为预言机（oracle），而非
 * 复用 {@link RbacDecision#resolvePermissions} 后盲信其结果——预言机在测试内部直接由
 * 「用户角色集合」与「角色→权限映射」重新求并，从而能同时检验 {@code isGranted} 与
 * {@code resolvePermissions} 两条实现路径。</p>
 *
 * <p>三条属性分别覆盖：</p>
 * <ol>
 *   <li><b>判定一致性</b>：{@code isGranted == oracleUnion.contains(permission)}，
 *       且 {@code resolvePermissions == oracleUnion}，且二者互相一致。</li>
 *   <li><b>分配/撤销在判定层的效果</b>：向用户某角色追加权限后即放行；从用户移除该角色或
 *       从角色移除该权限后，放行结果与变更后的最新矩阵一致。</li>
 *   <li><b>撤销既有权限</b>：将某已放行权限从所有角色移除、或清空用户角色集合后，不再放行。</li>
 * </ol>
 *
 * <p><b>Validates: Requirements 13.2, 13.3, 13.4</b></p>
 */
// Feature: house-rental-platform, Property 20: RBAC 权限判定一致性——对任意用户-角色-权限配置矩阵与受保护接口请求，放行该请求当且仅当该用户所属角色集合具备该接口对应权限；权限被分配或撤销后，后续请求的放行结果与最新权限集合一致。
class RbacDecisionPropertyTest {

    // ------------------------------------------------------------------
    // 领域对象：用户-角色-权限配置矩阵
    // ------------------------------------------------------------------

    /**
     * 一次随机生成的「用户-角色-权限」判定场景。
     *
     * @param universe          权限码全集（被分配权限均取自此集合）
     * @param rolePermissionMap 角色 ID → 该角色权限码集合
     * @param userRoles         用户所属角色 ID 集合（可能含未在映射中登记的「未知角色」，
     *                          用于检验 {@code perms == null} 分支的鲁棒性）
     * @param permission        待判定的权限码（取自 universe 内或 universe 外）
     */
    record Scenario(List<String> universe,
                    Map<Long, Set<String>> rolePermissionMap,
                    Set<Long> userRoles,
                    String permission) {

        /** 预言机：独立重新计算用户有效权限并集（不调用被测的 resolvePermissions）。 */
        Set<String> oracleUnion() {
            Set<String> union = new HashSet<>();
            for (Long roleId : userRoles) {
                Set<String> perms = rolePermissionMap.get(roleId);
                if (perms != null) {
                    union.addAll(perms);
                }
            }
            return union;
        }

        @Override
        public String toString() {
            return "Scenario{universe=" + universe
                    + ", map=" + rolePermissionMap
                    + ", userRoles=" + userRoles
                    + ", permission='" + permission + "'}";
        }
    }

    // ------------------------------------------------------------------
    // 生成器
    // ------------------------------------------------------------------

    /**
     * 完整场景生成器：随机权限全集规模 → 随机角色集合 → 每角色随机权限子集 →
     * 用户随机角色子集（含未知角色）→ 随机查询权限码（命中/未命中全集）。
     */
    @Provide
    Arbitrary<Scenario> scenarios() {
        return Arbitraries.integers().between(1, 10).flatMap(universeSize -> {
            List<String> universe = buildUniverse(universeSize);
            // 角色 ID 取自 1..20 的去重列表，规模 0–8（含「无任何角色」场景）。
            return Arbitraries.longs().between(1, 20).list().ofMaxSize(8).uniqueElements()
                    .flatMap(roleList -> {
                        Arbitrary<Map<Long, Set<String>>> mapArb = roleMapArbitrary(roleList, universe);
                        Arbitrary<Set<Long>> userRolesArb = userRolesArbitrary(roleList);
                        Arbitrary<String> permArb = permissionArbitrary(universe);
                        return Combinators.combine(mapArb, userRolesArb, permArb)
                                .as((map, userRoles, perm) -> new Scenario(universe, map, userRoles, perm));
                    });
        });
    }

    /** 权限码全集：{@code perm:0 .. perm:size-1}。 */
    private static List<String> buildUniverse(int size) {
        List<String> universe = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            universe.add("perm:" + i);
        }
        return universe;
    }

    /** 为给定角色列表中的每个角色，独立生成一个 universe 的随机子集作为其权限集合。 */
    private static Arbitrary<Map<Long, Set<String>>> roleMapArbitrary(List<Long> roleList,
                                                                      List<String> universe) {
        if (roleList.isEmpty()) {
            return Arbitraries.just(new HashMap<>());
        }
        List<Arbitrary<Set<String>>> perRolePerms = new ArrayList<>(roleList.size());
        for (int i = 0; i < roleList.size(); i++) {
            perRolePerms.add(Arbitraries.subsetOf(universe));
        }
        return Combinators.combine(perRolePerms).as(permSets -> {
            Map<Long, Set<String>> map = new HashMap<>();
            for (int i = 0; i < roleList.size(); i++) {
                map.put(roleList.get(i), new HashSet<>(permSets.get(i)));
            }
            return map;
        });
    }

    /**
     * 用户角色集合：已登记角色的随机子集，并叠加 0–2 个「未知角色」（ID 取自 1000–1010，
     * 必不在 map 键集中），以检验判定对未知角色（{@code perms == null}）的鲁棒性。
     */
    private static Arbitrary<Set<Long>> userRolesArbitrary(List<Long> roleList) {
        Arbitrary<Set<Long>> known = roleList.isEmpty()
                ? Arbitraries.just(Collections.emptySet())
                : Arbitraries.subsetOf(roleList);
        Arbitrary<Set<Long>> unknown = Arbitraries.longs().between(1000, 1010).set().ofMaxSize(2);
        return Combinators.combine(known, unknown).as((k, u) -> {
            Set<Long> all = new HashSet<>(k);
            all.addAll(u);
            return all;
        });
    }

    /** 查询权限码：约一半取自 universe 内（可能命中），约一半取自 universe 外（必不命中）。 */
    private static Arbitrary<String> permissionArbitrary(List<String> universe) {
        Arbitrary<String> inside = Arbitraries.of(universe);
        Arbitrary<String> outside = Arbitraries.of("absent:a", "absent:b", "absent:c");
        return Arbitraries.oneOf(inside, outside);
    }

    // ------------------------------------------------------------------
    // 属性 1：判定一致性（放行当且仅当并集具备该权限）
    // ------------------------------------------------------------------

    // Feature: house-rental-platform, Property 20: RBAC 权限判定一致性
    @Property(tries = 200)
    @Label("Property 20: isGranted 放行当且仅当用户角色权限并集包含该权限（以独立并集为预言机）")
    void grantedIffUnionContainsPermission(@ForAll("scenarios") Scenario s) {
        Set<String> oracle = s.oracleUnion();
        boolean expected = oracle.contains(s.permission);

        boolean actual = RbacDecision.isGranted(s.userRoles, s.rolePermissionMap, s.permission);
        assertThat(actual)
                .as("放行当且仅当独立计算的权限并集包含该权限")
                .isEqualTo(expected);

        // resolvePermissions 必须等于独立计算的并集。
        assertThat(RbacDecision.resolvePermissions(s.userRoles, s.rolePermissionMap))
                .as("resolvePermissions 必须等于用户角色权限集合之并集")
                .isEqualTo(oracle);

        // isGranted 必须与 resolvePermissions.contains 互相一致。
        assertThat(actual)
                .as("isGranted 必须与 resolvePermissions.contains 一致")
                .isEqualTo(RbacDecision.resolvePermissions(s.userRoles, s.rolePermissionMap)
                        .contains(s.permission));
    }

    // ------------------------------------------------------------------
    // 属性 2：分配 / 撤销在判定层的效果
    // ------------------------------------------------------------------

    // Feature: house-rental-platform, Property 20: RBAC 权限判定一致性
    @Property(tries = 200)
    @Label("Property 20: 向用户角色追加权限后放行；移除角色/权限后放行结果与最新矩阵一致")
    void assignmentAndRevocationFollowLatestMatrix(@ForAll("scenarios") Scenario s) {
        Assume.that(!s.userRoles.isEmpty());

        // 选用一个必不在 universe 内的新权限码，确保「分配前」必定未放行。
        String newPerm = "assigned-perm";
        assertThat(RbacDecision.isGranted(s.userRoles, s.rolePermissionMap, newPerm))
                .as("分配前：universe 外的新权限不应被放行")
                .isFalse();

        // 分配：向用户的某个角色追加该权限 → 必定放行。
        Long targetRole = s.userRoles.iterator().next();
        Map<Long, Set<String>> assigned = deepCopy(s.rolePermissionMap);
        assigned.computeIfAbsent(targetRole, k -> new HashSet<>()).add(newPerm);
        assertThat(RbacDecision.isGranted(s.userRoles, assigned, newPerm))
                .as("向用户所属角色追加权限后应被放行")
                .isTrue();

        // 撤销角色：从用户角色集合移除 targetRole 后，放行结果应与最新角色集合一致。
        Set<Long> rolesWithoutTarget = new HashSet<>(s.userRoles);
        rolesWithoutTarget.remove(targetRole);
        boolean heldByRemainingRole = rolesWithoutTarget.stream().anyMatch(roleId -> {
            Set<String> perms = assigned.get(roleId);
            return perms != null && perms.contains(newPerm);
        });
        assertThat(RbacDecision.isGranted(rolesWithoutTarget, assigned, newPerm))
                .as("移除该角色后，放行结果应与剩余角色是否仍持有该权限一致")
                .isEqualTo(heldByRemainingRole);

        // 撤销权限：从 targetRole 的权限集合移除该权限后，放行结果应与变更后的最新矩阵一致。
        Map<Long, Set<String>> permRevoked = deepCopy(assigned);
        permRevoked.get(targetRole).remove(newPerm);
        boolean heldByAnyUserRole = s.userRoles.stream().anyMatch(roleId -> {
            Set<String> perms = permRevoked.get(roleId);
            return perms != null && perms.contains(newPerm);
        });
        assertThat(RbacDecision.isGranted(s.userRoles, permRevoked, newPerm))
                .as("从角色移除该权限后，放行结果应与变更后的最新矩阵一致")
                .isEqualTo(heldByAnyUserRole);
    }

    // ------------------------------------------------------------------
    // 属性 3：撤销既有已放行权限后不再放行
    // ------------------------------------------------------------------

    // Feature: house-rental-platform, Property 20: RBAC 权限判定一致性
    @Property(tries = 200)
    @Label("Property 20: 将已放行权限从所有角色移除、或清空用户角色后均不再放行")
    void revokingGrantedPermissionRemovesAccess(@ForAll("scenarios") Scenario s) {
        Set<String> union = s.oracleUnion();
        Assume.that(!union.isEmpty());

        String grantedPerm = union.iterator().next();
        assertThat(RbacDecision.isGranted(s.userRoles, s.rolePermissionMap, grantedPerm))
                .as("前置条件：该权限当前应被放行")
                .isTrue();

        // 从所有角色的权限集合中移除该权限 → 不再放行。
        Map<Long, Set<String>> revokedEverywhere = deepCopy(s.rolePermissionMap);
        for (Set<String> perms : revokedEverywhere.values()) {
            perms.remove(grantedPerm);
        }
        assertThat(RbacDecision.isGranted(s.userRoles, revokedEverywhere, grantedPerm))
                .as("从所有角色移除该权限后不应再放行")
                .isFalse();

        // 清空用户角色集合 → 任何权限都不再放行。
        assertThat(RbacDecision.isGranted(Collections.emptySet(), s.rolePermissionMap, grantedPerm))
                .as("用户不再持有任何角色后不应再放行任何权限")
                .isFalse();
    }

    // ------------------------------------------------------------------
    // 辅助
    // ------------------------------------------------------------------

    /** 深拷贝角色→权限映射，使变更（分配/撤销）不污染原矩阵。 */
    private static Map<Long, Set<String>> deepCopy(Map<Long, Set<String>> source) {
        Map<Long, Set<String>> copy = new HashMap<>();
        for (Map.Entry<Long, Set<String>> e : source.entrySet()) {
            copy.put(e.getKey(), new HashSet<>(e.getValue()));
        }
        return copy;
    }
}
