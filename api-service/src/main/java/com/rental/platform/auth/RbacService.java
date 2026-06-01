package com.rental.platform.auth;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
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
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * RBAC 模型与权限判定/生效/审计服务（AuthService 的 RBAC 部分，需求 13.1–13.4/13.6/13.7）。
 *
 * <p>基于角色（{@code role}）、权限（{@code permission}）、用户-角色（{@code user_role}）、
 * 角色-权限（{@code role_permission}）四表实现：</p>
 * <ul>
 *   <li><b>权限分配（{@link #assignPermissions}）</b>：校验权限集合规模 1–500 与全部权限项有效性；
 *       任一无效即整批原子拒绝、角色原有权限集合保持不变（需求 13.6）。</li>
 *   <li><b>权限判定（{@link #hasPermission}）</b>：解析用户角色集合与其权限并集，判定是否具备某权限码；
 *       判定逻辑下沉到纯函数 {@link RbacDecision} 以便属性测试直接驱动（需求 13.3，Property 20）。</li>
 *   <li><b>角色授予/撤销（{@link #assignRole}/{@link #revokeRole}）</b>：维护用户-角色关联（需求 13.4）。</li>
 *   <li><b>生效时效</b>：任一权限变更后失效权限缓存（{@link PermissionCache#invalidateAll()}），
 *       使变更在 5 秒内对后续请求生效（需求 13.2/13.4）。缓存为可选依赖，缺失时退化为直连数据库解析。</li>
 *   <li><b>审计</b>：每次权限变更经只追加审计组件 {@link AuditService#append} 写入（操作人、时间精确到秒、
 *       变更前/后内容），仅插入不更新删除（需求 13.5）。审计写入与权限写入处于同一事务，
 *       权限变更失败回滚时审计亦不留痕，保证「失败即零变更」（需求 13.6）。</li>
 * </ul>
 *
 * <p>注：受保护接口在缺权限时返回 HTTP 403（需求 13.7）由网关/安全层基于本服务的
 * {@link #hasPermission} 判定原语实施，本服务只提供判定与变更能力。</p>
 */
@Service
public class RbacService {

    /** 角色可分配权限集合的下限（含），需求 13.2/13.6。 */
    public static final int MIN_PERMISSIONS = 1;

    /** 角色可分配权限集合的上限（含），需求 13.2/13.6。 */
    public static final int MAX_PERMISSIONS = 500;

    /** 审计 target 前缀：角色权限分配。 */
    static final String TARGET_ROLE_PREFIX = "role:";

    private final RoleMapper roleMapper;
    private final PermissionMapper permissionMapper;
    private final RolePermissionMapper rolePermissionMapper;
    private final UserRoleMapper userRoleMapper;
    private final AuditService auditService;

    /** 可选权限缓存：无 Redis 环境下为 {@code null}，此时每次直连数据库解析（始终最新）。 */
    private final PermissionCache permissionCache;

    public RbacService(RoleMapper roleMapper,
                       PermissionMapper permissionMapper,
                       RolePermissionMapper rolePermissionMapper,
                       UserRoleMapper userRoleMapper,
                       AuditService auditService,
                       ObjectProvider<PermissionCache> permissionCacheProvider) {
        this.roleMapper = roleMapper;
        this.permissionMapper = permissionMapper;
        this.rolePermissionMapper = rolePermissionMapper;
        this.userRoleMapper = userRoleMapper;
        this.auditService = auditService;
        this.permissionCache = permissionCacheProvider.getIfAvailable();
    }

    // ---------------------------------------------------------------------
    // 权限分配（需求 13.2 / 13.6）
    // ---------------------------------------------------------------------

    /**
     * 为指定角色分配一组权限（整批替换其权限集合）。
     *
     * <p>原子性保证（需求 13.6）：先校验集合规模（1–500）与全部权限项有效性，任一无效则整批拒绝、
     * 不做任何写入、角色原有权限集合保持不变并抛出 {@link ValidationException}；校验通过后在单一事务内
     * 重建该角色的权限集合，写入审计并失效缓存。</p>
     *
     * @param roleId        目标角色 ID
     * @param permissionIds 待分配的权限 ID 集合（去重后规模须落在 1–500）
     * @param operatorId    操作人标识（写入审计）
     * @throws ResourceNotFoundException 角色不存在
     * @throws ValidationException       集合规模越界或包含无效/不存在的权限项
     */
    @Transactional
    public void assignPermissions(Long roleId, Set<Long> permissionIds, Long operatorId) {
        Role role = roleMapper.selectById(roleId);
        if (role == null) {
            throw new ResourceNotFoundException("角色不存在: roleId=" + roleId);
        }

        Set<Long> requested = permissionIds == null ? Collections.emptySet() : new HashSet<>(permissionIds);
        if (requested.size() < MIN_PERMISSIONS || requested.size() > MAX_PERMISSIONS) {
            throw new ValidationException(
                    "权限集合规模须为 " + MIN_PERMISSIONS + "–" + MAX_PERMISSIONS
                            + " 项，实际 " + requested.size() + " 项");
        }

        // 校验全部权限项存在；任一无效即整批拒绝（需求 13.6）
        List<Permission> found = permissionMapper.selectBatchIds(requested);
        Set<Long> validIds = found.stream().map(Permission::getId).collect(Collectors.toSet());
        if (validIds.size() != requested.size()) {
            Set<Long> invalid = new TreeSet<>(requested);
            invalid.removeAll(validIds);
            throw new ValidationException("包含无效或不存在的权限项: " + invalid);
        }

        // 记录变更前集合（用于审计与「失败保持不变」语义的对照）
        Set<Long> before = currentRolePermissionIds(roleId);

        // 整批替换：删除旧关联，写入新关联（单一事务，异常自动回滚 -> 原集合不变）
        rolePermissionMapper.delete(
                new LambdaQueryWrapper<RolePermission>().eq(RolePermission::getRoleId, roleId));
        for (Long permissionId : requested) {
            RolePermission rp = new RolePermission();
            rp.setRoleId(roleId);
            rp.setPermissionId(permissionId);
            rolePermissionMapper.insert(rp);
        }

        auditService.append(operatorId, AuditAction.PERMISSION_CHANGE,
                TARGET_ROLE_PREFIX + roleId,
                "permissions=" + formatIds(before),
                "permissions=" + formatIds(requested));

        invalidatePermissionCache();
    }

    // ---------------------------------------------------------------------
    // 用户-角色授予/撤销（需求 13.4）
    // ---------------------------------------------------------------------

    /**
     * 为用户授予某角色（幂等：已存在的关联不重复写入）。
     *
     * @param userType   用户类型（ADMIN/AGENT/TENANT）
     * @param userId     用户 ID
     * @param roleId     角色 ID
     * @param operatorId 操作人标识
     * @return 是否新增了关联（{@code false} 表示该关联此前已存在）
     * @throws ResourceNotFoundException 角色不存在
     */
    @Transactional
    public boolean assignRole(String userType, Long userId, Long roleId, Long operatorId) {
        if (roleMapper.selectById(roleId) == null) {
            throw new ResourceNotFoundException("角色不存在: roleId=" + roleId);
        }
        long existing = userRoleMapper.selectCount(
                new LambdaQueryWrapper<UserRole>()
                        .eq(UserRole::getUserType, userType)
                        .eq(UserRole::getUserId, userId)
                        .eq(UserRole::getRoleId, roleId));
        if (existing > 0) {
            return false;
        }
        UserRole ur = new UserRole();
        ur.setUserType(userType);
        ur.setUserId(userId);
        ur.setRoleId(roleId);
        userRoleMapper.insert(ur);

        auditService.append(operatorId, AuditAction.PERMISSION_CHANGE,
                userType + ":" + userId,
                "roles:-",
                "roles:+" + roleId);

        invalidatePermissionCache();
        return true;
    }

    /**
     * 撤销用户的某角色，移除其因该角色获得的权限。
     *
     * <p>撤销后失效缓存，使该用户在 5 秒内发起的受限请求按最新（已移除）权限被判定（需求 13.4）。</p>
     *
     * @param userType   用户类型
     * @param userId     用户 ID
     * @param roleId     角色 ID
     * @param operatorId 操作人标识
     * @return 是否实际移除了关联（{@code false} 表示该关联本不存在）
     */
    @Transactional
    public boolean revokeRole(String userType, Long userId, Long roleId, Long operatorId) {
        int removed = userRoleMapper.delete(
                new LambdaQueryWrapper<UserRole>()
                        .eq(UserRole::getUserType, userType)
                        .eq(UserRole::getUserId, userId)
                        .eq(UserRole::getRoleId, roleId));
        if (removed <= 0) {
            return false;
        }
        auditService.append(operatorId, AuditAction.PERMISSION_CHANGE,
                userType + ":" + userId,
                "roles:+" + roleId,
                "roles:-" + roleId);

        invalidatePermissionCache();
        return true;
    }

    // ---------------------------------------------------------------------
    // 权限判定（需求 13.3 / 13.7，Property 20）
    // ---------------------------------------------------------------------

    /**
     * 判定用户是否具备某权限码。
     *
     * <p>优先命中权限缓存；未命中则从数据库解析「用户角色集合 → 权限并集」，经纯函数
     * {@link RbacDecision} 计算后回填缓存。判定语义：当且仅当用户所属任一角色具备该权限码时为真
     * （需求 13.3，Property 20）。</p>
     *
     * @param userType       用户类型（ADMIN/AGENT/TENANT）
     * @param userId         用户 ID
     * @param permissionCode 待判定的权限码
     * @return 是否具备该权限
     */
    public boolean hasPermission(String userType, Long userId, String permissionCode) {
        if (permissionCode == null) {
            return false;
        }
        Set<String> resolved = resolveUserPermissions(userType, userId);
        return resolved.contains(permissionCode);
    }

    /**
     * 解析用户的有效权限码集合（用户所属全部角色的权限并集）。
     *
     * <p>命中缓存直接返回；否则从数据库构造「角色 → 权限码集合」映射并经 {@link RbacDecision}
     * 求并集，随后回填缓存。无缓存组件时每次直连数据库（结果始终为最新状态）。</p>
     *
     * @param userType 用户类型
     * @param userId   用户 ID
     * @return 用户有效权限码集合（永不为 {@code null}）
     */
    public Set<String> resolveUserPermissions(String userType, Long userId) {
        if (userId == null) {
            return Collections.emptySet();
        }
        if (permissionCache != null) {
            Optional<Set<String>> cached = permissionCache.get(userType, userId);
            if (cached.isPresent()) {
                return cached.get();
            }
        }

        Set<Long> userRoles = userRoleMapper.selectList(
                        new LambdaQueryWrapper<UserRole>()
                                .eq(UserRole::getUserType, userType)
                                .eq(UserRole::getUserId, userId))
                .stream().map(UserRole::getRoleId).collect(Collectors.toCollection(LinkedHashSet::new));

        Map<Long, Set<String>> rolePermissionMap = buildRolePermissionMap(userRoles);
        Set<String> resolved = RbacDecision.resolvePermissions(userRoles, rolePermissionMap);

        if (permissionCache != null) {
            permissionCache.put(userType, userId, resolved);
        }
        return resolved;
    }

    // ---------------------------------------------------------------------
    // 内部辅助
    // ---------------------------------------------------------------------

    /** 构造「角色 ID → 权限码集合」映射，供纯判定函数使用。 */
    private Map<Long, Set<String>> buildRolePermissionMap(Set<Long> roleIds) {
        Map<Long, Set<String>> map = new HashMap<>();
        if (roleIds == null || roleIds.isEmpty()) {
            return map;
        }
        List<RolePermission> rolePermissions = rolePermissionMapper.selectList(
                new LambdaQueryWrapper<RolePermission>().in(RolePermission::getRoleId, roleIds));
        if (rolePermissions.isEmpty()) {
            return map;
        }
        Set<Long> permissionIds = rolePermissions.stream()
                .map(RolePermission::getPermissionId).collect(Collectors.toSet());
        Map<Long, String> idToCode = permissionMapper.selectBatchIds(permissionIds).stream()
                .collect(Collectors.toMap(Permission::getId, Permission::getCode));
        for (RolePermission rp : rolePermissions) {
            String code = idToCode.get(rp.getPermissionId());
            if (code != null) {
                map.computeIfAbsent(rp.getRoleId(), k -> new HashSet<>()).add(code);
            }
        }
        return map;
    }

    /** 读取角色当前权限 ID 集合。 */
    private Set<Long> currentRolePermissionIds(Long roleId) {
        return rolePermissionMapper.selectList(
                        new LambdaQueryWrapper<RolePermission>().eq(RolePermission::getRoleId, roleId))
                .stream().map(RolePermission::getPermissionId)
                .collect(Collectors.toCollection(TreeSet::new));
    }

    /** 失效权限缓存（无缓存组件时为空操作）。 */
    private void invalidatePermissionCache() {
        if (permissionCache != null) {
            permissionCache.invalidateAll();
        }
    }

    /** 将权限 ID 集合格式化为有序文本，作为审计的变更前/后内容。 */
    private String formatIds(Set<Long> ids) {
        List<Long> sorted = new ArrayList<>(ids);
        Collections.sort(sorted);
        return sorted.toString();
    }
}
