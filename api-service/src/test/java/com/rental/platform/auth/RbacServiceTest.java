package com.rental.platform.auth;

import com.rental.platform.auth.cache.PermissionCache;
import com.rental.platform.auth.entity.Permission;
import com.rental.platform.auth.entity.Role;
import com.rental.platform.auth.entity.RolePermission;
import com.rental.platform.auth.entity.UserRole;
import com.rental.platform.auth.mapper.PermissionMapper;
import com.rental.platform.auth.mapper.RoleMapper;
import com.rental.platform.auth.mapper.RolePermissionMapper;
import com.rental.platform.auth.mapper.UserRoleMapper;
import com.rental.platform.common.audit.AuditAction;
import com.rental.platform.common.audit.AuditService;
import com.rental.platform.common.exception.ResourceNotFoundException;
import com.rental.platform.common.exception.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link RbacService} 行为单元测试（任务 3.6）。
 *
 * <p>在 mapper 边界使用 Mockito 桩，聚焦验证服务自身的真实分支逻辑：</p>
 * <ul>
 *   <li>权限集合规模校验（1–500）与无效项整批拒绝 + 原集合不变（需求 13.6）。</li>
 *   <li>角色撤销移除关联并失效缓存（需求 13.4）。</li>
 *   <li>每次权限变更写入只追加审计（需求 13.5），失败时不写审计、不失效缓存。</li>
 *   <li>权限判定经数据库解析后命中（需求 13.3）。</li>
 * </ul>
 *
 * <p>注：{@code BaseMapper} 存在 {@code insert(T)} 与 {@code insert(Collection)} 重载，
 * 验证时统一使用带类型的 {@code any(X.class)} 匹配器以消除歧义。</p>
 */
class RbacServiceTest {

    private RoleMapper roleMapper;
    private PermissionMapper permissionMapper;
    private RolePermissionMapper rolePermissionMapper;
    private UserRoleMapper userRoleMapper;
    private AuditService auditService;
    private PermissionCache permissionCache;
    private RbacService service;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        roleMapper = mock(RoleMapper.class);
        permissionMapper = mock(PermissionMapper.class);
        rolePermissionMapper = mock(RolePermissionMapper.class);
        userRoleMapper = mock(UserRoleMapper.class);
        auditService = mock(AuditService.class);
        permissionCache = mock(PermissionCache.class);

        ObjectProvider<PermissionCache> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(permissionCache);

        service = new RbacService(roleMapper, permissionMapper, rolePermissionMapper,
                userRoleMapper, auditService, provider);
    }

    private void givenRoleExists(long roleId) {
        Role role = new Role();
        role.setId(roleId);
        when(roleMapper.selectById(roleId)).thenReturn(role);
    }

    private List<Permission> permissionsFor(Set<Long> ids) {
        return ids.stream().map(id -> {
            Permission p = new Permission();
            p.setId(id);
            p.setCode("perm:" + id);
            return p;
        }).collect(Collectors.toList());
    }

    @Test
    void assignPermissions_validSet_persistsAndAudits() {
        givenRoleExists(10L);
        Set<Long> ids = new LinkedHashSet<>(List.of(1L, 2L, 3L));
        when(permissionMapper.selectBatchIds(anyCollection())).thenReturn(permissionsFor(ids));
        // currentRolePermissionIds 查询：返回旧集合（空）
        when(rolePermissionMapper.selectList(any())).thenReturn(new ArrayList<>());

        service.assignPermissions(10L, ids, 99L);

        // 旧关联被删除，新关联逐条写入
        verify(rolePermissionMapper).delete(any());
        verify(rolePermissionMapper, times(3)).insert(any(RolePermission.class));
        // 写入一条审计
        verify(auditService, times(1)).append(any(), anyString(), anyString(), anyString(), anyString());
        // 失效缓存（5s 内生效）
        verify(permissionCache, times(1)).invalidateAll();
    }

    @Test
    void assignPermissions_emptySet_rejectedNoWrite() {
        givenRoleExists(10L);

        assertThrows(ValidationException.class,
                () -> service.assignPermissions(10L, Set.of(), 99L));

        verify(rolePermissionMapper, never()).delete(any());
        verify(rolePermissionMapper, never()).insert(any(RolePermission.class));
        verify(auditService, never()).append(any(), anyString(), anyString(), anyString(), anyString());
        verify(permissionCache, never()).invalidateAll();
    }

    @Test
    void assignPermissions_over500_rejectedNoWrite() {
        givenRoleExists(10L);
        Set<Long> ids = LongStream.rangeClosed(1, 501).boxed()
                .collect(Collectors.toCollection(LinkedHashSet::new));

        ValidationException ex = assertThrows(ValidationException.class,
                () -> service.assignPermissions(10L, ids, 99L));
        assertTrue(ex.getMessage().contains("501"));

        verify(rolePermissionMapper, never()).delete(any());
        verify(rolePermissionMapper, never()).insert(any(RolePermission.class));
        verify(auditService, never()).append(any(), anyString(), anyString(), anyString(), anyString());
        verify(permissionCache, never()).invalidateAll();
    }

    @Test
    void assignPermissions_exactly500_accepted() {
        givenRoleExists(10L);
        Set<Long> ids = LongStream.rangeClosed(1, 500).boxed()
                .collect(Collectors.toCollection(LinkedHashSet::new));
        when(permissionMapper.selectBatchIds(anyCollection())).thenReturn(permissionsFor(ids));
        when(rolePermissionMapper.selectList(any())).thenReturn(new ArrayList<>());

        service.assignPermissions(10L, ids, 99L);

        verify(rolePermissionMapper, times(500)).insert(any(RolePermission.class));
        verify(auditService, times(1)).append(any(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void assignPermissions_containsInvalid_rejectedAtomicallyNoWrite() {
        givenRoleExists(10L);
        Set<Long> requested = new LinkedHashSet<>(List.of(1L, 2L, 999L));
        // 仅 1、2 存在，999 不存在 -> 整批拒绝
        when(permissionMapper.selectBatchIds(anyCollection()))
                .thenReturn(permissionsFor(Set.of(1L, 2L)));

        ValidationException ex = assertThrows(ValidationException.class,
                () -> service.assignPermissions(10L, requested, 99L));
        assertTrue(ex.getMessage().contains("999"), "错误信息应指明无效权限项 999");

        // 原集合保持不变：未删除、未插入、未审计、未失效缓存
        verify(rolePermissionMapper, never()).delete(any());
        verify(rolePermissionMapper, never()).insert(any(RolePermission.class));
        verify(auditService, never()).append(any(), anyString(), anyString(), anyString(), anyString());
        verify(permissionCache, never()).invalidateAll();
    }

    @Test
    void assignPermissions_roleNotFound_throwsNotFound() {
        when(roleMapper.selectById(404L)).thenReturn(null);

        assertThrows(ResourceNotFoundException.class,
                () -> service.assignPermissions(404L, Set.of(1L), 99L));
        verify(rolePermissionMapper, never()).insert(any(RolePermission.class));
    }

    @Test
    void revokeRole_existing_removesAndInvalidatesAndAudits() {
        when(userRoleMapper.delete(any())).thenReturn(1);

        boolean removed = service.revokeRole("ADMIN", 7L, 10L, 99L);

        assertTrue(removed);
        verify(auditService, times(1)).append(any(), anyString(), anyString(), anyString(), anyString());
        verify(permissionCache, times(1)).invalidateAll();
    }

    @Test
    void revokeRole_nonExisting_noAuditNoInvalidate() {
        when(userRoleMapper.delete(any())).thenReturn(0);

        boolean removed = service.revokeRole("ADMIN", 7L, 10L, 99L);

        assertFalse(removed);
        verify(auditService, never()).append(any(), anyString(), anyString(), anyString(), anyString());
        verify(permissionCache, never()).invalidateAll();
    }

    @Test
    void assignRole_new_insertsInvalidatesAudits() {
        givenRoleExists(10L);
        when(userRoleMapper.selectCount(any())).thenReturn(0L);

        boolean added = service.assignRole("ADMIN", 7L, 10L, 99L);

        assertTrue(added);
        verify(userRoleMapper, times(1)).insert(any(UserRole.class));
        verify(auditService, times(1)).append(any(), anyString(), anyString(), anyString(), anyString());
        verify(permissionCache, times(1)).invalidateAll();
    }

    @Test
    void assignRole_alreadyExists_idempotentNoWrite() {
        givenRoleExists(10L);
        when(userRoleMapper.selectCount(any())).thenReturn(1L);

        boolean added = service.assignRole("ADMIN", 7L, 10L, 99L);

        assertFalse(added);
        verify(userRoleMapper, never()).insert(any(UserRole.class));
        verify(auditService, never()).append(any(), anyString(), anyString(), anyString(), anyString());
        verify(permissionCache, never()).invalidateAll();
    }

    @Test
    void hasPermission_resolvesFromDbWhenCacheMiss() {
        // 缓存未命中
        when(permissionCache.get(eq("ADMIN"), eq(7L))).thenReturn(Optional.empty());
        // 用户持有角色 1
        UserRole ur = new UserRole();
        ur.setUserType("ADMIN");
        ur.setUserId(7L);
        ur.setRoleId(1L);
        when(userRoleMapper.selectList(any())).thenReturn(List.of(ur));
        // 角色 1 关联权限 100
        RolePermission rp = new RolePermission();
        rp.setRoleId(1L);
        rp.setPermissionId(100L);
        when(rolePermissionMapper.selectList(any())).thenReturn(List.of(rp));
        Permission perm = new Permission();
        perm.setId(100L);
        perm.setCode("order:approve");
        when(permissionMapper.selectBatchIds(anyCollection())).thenReturn(List.of(perm));

        assertTrue(service.hasPermission("ADMIN", 7L, "order:approve"));
        assertFalse(service.hasPermission("ADMIN", 7L, "listing:delete"));
        // 解析结果回填缓存
        verify(permissionCache, times(2)).put(eq("ADMIN"), eq(7L), any());
    }

    @Test
    void hasPermission_cacheHit_skipsDb() {
        when(permissionCache.get(eq("ADMIN"), eq(7L)))
                .thenReturn(Optional.of(Set.of("order:approve")));

        assertTrue(service.hasPermission("ADMIN", 7L, "order:approve"));
        assertFalse(service.hasPermission("ADMIN", 7L, "order:reject"));
        // 命中缓存则不查询用户角色
        verify(userRoleMapper, never()).selectList(any());
    }

    @Test
    void hasPermission_nullCode_false() {
        assertFalse(service.hasPermission("ADMIN", 7L, null));
    }

    @Test
    void resolveUserPermissions_nullUserId_empty() {
        assertEquals(Set.of(), service.resolveUserPermissions("ADMIN", null));
    }
}
