package com.rental.platform.useradmin;

import java.time.LocalDateTime;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.rental.platform.common.audit.AuditAction;
import com.rental.platform.common.audit.AuditService;
import com.rental.platform.common.exception.BusinessException;
import com.rental.platform.common.exception.ErrorCode;
import com.rental.platform.common.exception.ResourceNotFoundException;
import com.rental.platform.common.exception.ValidationException;
import com.rental.platform.common.pagination.PageCaps;
import com.rental.platform.common.pagination.PageRequest;
import com.rental.platform.common.pagination.PageResult;
import com.rental.platform.usercenter.entity.Agent;
import com.rental.platform.usercenter.entity.Tenant;
import com.rental.platform.usercenter.mapper.AgentMapper;
import com.rental.platform.usercenter.mapper.TenantMapper;

/**
 * 用户管理服务（UserAdminService，需求 9）。
 *
 * <p>承载账户分页筛选、禁用/启用（联动登录受理）、经纪人资质审核与状态变更审计：</p>
 * <ul>
 *   <li><b>账户分页</b>（需求 9.1）：按昵称模糊/状态筛选，每页 20–100。</li>
 *   <li><b>禁用/启用</b>（需求 9.2/9.3/9.4）："正常"→"已禁用"、"已禁用"→"正常"；非法状态/不存在账户拒绝
 *       且状态不变。禁用后登录被拒（由 AuthService 依据账户状态联动）。</li>
 *   <li><b>经纪人资质审核</b>（需求 9.5/9.6/9.7）：通过/驳回（驳回原因 1–500 字符必填，空或超长拒绝）。</li>
 *   <li><b>审计</b>（需求 9.8）：状态变更写 append-only 审计（操作人/时间/前后状态）。</li>
 * </ul>
 */
@Service
public class UserAdminService {

    /** 账户状态：正常。 */
    public static final String STATUS_ACTIVE = "ACTIVE";

    /** 账户状态：已禁用。 */
    public static final String STATUS_DISABLED = "DISABLED";

    /** 经纪人资质：待审核。 */
    public static final String QUALIFY_PENDING = "PENDING_AUDIT";

    /** 经纪人资质：已认证。 */
    public static final String QUALIFY_CERTIFIED = "CERTIFIED";

    /** 经纪人资质：审核未通过。 */
    public static final String QUALIFY_FAILED = "AUDIT_FAILED";

    /** 驳回原因最大长度（需求 9.6）。 */
    public static final int REJECT_REASON_MAX = 500;

    private final TenantMapper tenantMapper;
    private final AgentMapper agentMapper;
    private final AuditService auditService;

    public UserAdminService(TenantMapper tenantMapper, AgentMapper agentMapper, AuditService auditService) {
        this.tenantMapper = Objects.requireNonNull(tenantMapper, "tenantMapper 不能为空");
        this.agentMapper = Objects.requireNonNull(agentMapper, "agentMapper 不能为空");
        this.auditService = Objects.requireNonNull(auditService, "auditService 不能为空");
    }

    // ------------------------------------------------------------------
    // 账户分页（需求 9.1）
    // ------------------------------------------------------------------

    /**
     * 承租人账户分页筛选（需求 9.1）：昵称模糊 1–50、状态筛选，每页 20–100。
     *
     * @param nickname 昵称模糊关键字（{@code null} 不筛选）
     * @param status   账户状态（{@code null} 不筛选）
     * @param rawPage  页号
     * @param rawSize  每页条数（≤100）
     * @return 账户分页结果
     */
    public PageResult<Tenant> pageTenants(String nickname, String status, Integer rawPage, Integer rawSize) {
        if (nickname != null && nickname.length() > 50) {
            throw new ValidationException("昵称筛选关键字长度不得超过 50 字符");
        }
        PageRequest pageRequest = PageRequest.of(rawPage, rawSize, PageCaps.LIST_MAX);
        Page<Tenant> page = Page.of(pageRequest.page(), pageRequest.size());
        IPage<Tenant> result = tenantMapper.selectPage(page, new LambdaQueryWrapper<Tenant>()
                .like(nickname != null && !nickname.isBlank(), Tenant::getNickname, nickname)
                .eq(status != null, Tenant::getStatus, status)
                .orderByDesc(Tenant::getId));
        return PageResult.of(result.getRecords(), result.getTotal(), pageRequest);
    }

    // ------------------------------------------------------------------
    // 禁用 / 启用（需求 9.2/9.3/9.4/9.8）
    // ------------------------------------------------------------------

    /**
     * 禁用承租人账户（需求 9.2/9.4）："正常"→"已禁用"；非"正常"或不存在拒绝且状态不变。写审计（需求 9.8）。
     *
     * @param tenantId   承租人 ID
     * @param operatorId 操作人标识
     * @return 禁用后的账户
     */
    @Transactional
    public Tenant disableTenant(Long tenantId, Long operatorId) {
        Tenant tenant = requireTenant(tenantId);
        if (!STATUS_ACTIVE.equals(tenant.getStatus())) {
            throw new BusinessException(ErrorCode.BUSINESS_PRECONDITION, "仅正常账户可被禁用");
        }
        tenant.setStatus(STATUS_DISABLED);
        tenant.setUpdatedAt(LocalDateTime.now());
        tenantMapper.updateById(tenant);
        auditService.append(operatorId, AuditAction.ACCOUNT_STATUS_CHANGE,
                "tenant:" + tenantId, STATUS_ACTIVE, STATUS_DISABLED);
        return tenant;
    }

    /**
     * 启用承租人账户（需求 9.3/9.4）："已禁用"→"正常"；非"已禁用"或不存在拒绝且状态不变。写审计（需求 9.8）。
     *
     * @param tenantId   承租人 ID
     * @param operatorId 操作人标识
     * @return 启用后的账户
     */
    @Transactional
    public Tenant enableTenant(Long tenantId, Long operatorId) {
        Tenant tenant = requireTenant(tenantId);
        if (!STATUS_DISABLED.equals(tenant.getStatus())) {
            throw new BusinessException(ErrorCode.BUSINESS_PRECONDITION, "仅已禁用账户可被启用");
        }
        tenant.setStatus(STATUS_ACTIVE);
        tenant.setUpdatedAt(LocalDateTime.now());
        tenantMapper.updateById(tenant);
        auditService.append(operatorId, AuditAction.ACCOUNT_STATUS_CHANGE,
                "tenant:" + tenantId, STATUS_DISABLED, STATUS_ACTIVE);
        return tenant;
    }

    // ------------------------------------------------------------------
    // 经纪人资质审核（需求 9.5/9.6/9.7/9.8）
    // ------------------------------------------------------------------

    /**
     * 审核通过经纪人资质（需求 9.5）："待审核"→"已认证"。写审计。
     *
     * @param agentId    经纪人 ID
     * @param operatorId 操作人标识
     * @return 审核通过后的经纪人
     */
    @Transactional
    public Agent approveAgent(Long agentId, Long operatorId) {
        Agent agent = requireAgent(agentId);
        if (!QUALIFY_PENDING.equals(agent.getQualifyStatus())) {
            throw new BusinessException(ErrorCode.BUSINESS_PRECONDITION, "仅待审核经纪人可通过资质审核");
        }
        String before = agent.getQualifyStatus();
        agent.setQualifyStatus(QUALIFY_CERTIFIED);
        agent.setUpdatedAt(LocalDateTime.now());
        agentMapper.updateById(agent);
        auditService.append(operatorId, AuditAction.ACCOUNT_STATUS_CHANGE,
                "agent-qualify:" + agentId, before, QUALIFY_CERTIFIED);
        return agent;
    }

    /**
     * 驳回经纪人资质（需求 9.6）："待审核"→"审核未通过"，驳回原因 1–500 字符必填。写审计。
     *
     * @param agentId    经纪人 ID
     * @param reason     驳回原因（1–500 字符）
     * @param operatorId 操作人标识
     * @return 驳回后的经纪人
     */
    @Transactional
    public Agent rejectAgent(Long agentId, String reason, Long operatorId) {
        if (reason == null || reason.trim().isEmpty()) {
            throw new ValidationException("驳回原因不能为空");
        }
        if (reason.length() > REJECT_REASON_MAX) {
            throw new ValidationException("驳回原因长度不得超过 " + REJECT_REASON_MAX + " 字符");
        }
        Agent agent = requireAgent(agentId);
        if (!QUALIFY_PENDING.equals(agent.getQualifyStatus())) {
            throw new BusinessException(ErrorCode.BUSINESS_PRECONDITION, "仅待审核经纪人可驳回");
        }
        String before = agent.getQualifyStatus();
        agent.setQualifyStatus(QUALIFY_FAILED);
        agent.setRejectReason(reason);
        agent.setUpdatedAt(LocalDateTime.now());
        agentMapper.updateById(agent);
        auditService.append(operatorId, AuditAction.ACCOUNT_STATUS_CHANGE,
                "agent-qualify:" + agentId, before, QUALIFY_FAILED);
        return agent;
    }

    // ------------------------------------------------------------------
    // 内部辅助
    // ------------------------------------------------------------------

    private Tenant requireTenant(Long tenantId) {
        if (tenantId == null) {
            throw new ResourceNotFoundException("账户不存在");
        }
        Tenant tenant = tenantMapper.selectById(tenantId);
        if (tenant == null) {
            throw new ResourceNotFoundException("账户不存在");
        }
        return tenant;
    }

    private Agent requireAgent(Long agentId) {
        if (agentId == null) {
            throw new ResourceNotFoundException("经纪人不存在");
        }
        Agent agent = agentMapper.selectById(agentId);
        if (agent == null) {
            throw new ResourceNotFoundException("经纪人不存在");
        }
        return agent;
    }
}
