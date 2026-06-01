package com.rental.platform.useradmin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.rental.platform.common.audit.AuditService;
import com.rental.platform.common.exception.BusinessException;
import com.rental.platform.common.exception.ResourceNotFoundException;
import com.rental.platform.common.exception.ValidationException;
import com.rental.platform.usercenter.entity.Agent;
import com.rental.platform.usercenter.entity.Tenant;
import com.rental.platform.usercenter.mapper.AgentMapper;
import com.rental.platform.usercenter.mapper.TenantMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link UserAdminService} 行为单元测试（任务 17.1，需求 9）。
 */
class UserAdminServiceTest {

    private TenantMapper tenantMapper;
    private AgentMapper agentMapper;
    private AuditService audit;
    private UserAdminService service;

    @BeforeEach
    void setUp() {
        tenantMapper = mock(TenantMapper.class);
        agentMapper = mock(AgentMapper.class);
        audit = mock(AuditService.class);
        service = new UserAdminService(tenantMapper, agentMapper, audit);
    }

    private Tenant tenant(String status) {
        Tenant t = new Tenant();
        t.setId(1L);
        t.setStatus(status);
        return t;
    }

    private Agent agent(String qualify) {
        Agent a = new Agent();
        a.setId(2L);
        a.setQualifyStatus(qualify);
        return a;
    }

    @Test
    void disable_active_movesToDisabled_andAudits() {
        when(tenantMapper.selectById(1L)).thenReturn(tenant(UserAdminService.STATUS_ACTIVE));
        Tenant result = service.disableTenant(1L, 99L);
        assertEquals(UserAdminService.STATUS_DISABLED, result.getStatus());
        verify(audit).append(anyLong(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void disable_nonExistent_throwsNotFound() {
        when(tenantMapper.selectById(404L)).thenReturn(null);
        assertThrows(ResourceNotFoundException.class, () -> service.disableTenant(404L, 99L));
    }

    @Test
    void enable_disabled_movesToActive() {
        when(tenantMapper.selectById(1L)).thenReturn(tenant(UserAdminService.STATUS_DISABLED));
        Tenant result = service.enableTenant(1L, 99L);
        assertEquals(UserAdminService.STATUS_ACTIVE, result.getStatus());
    }

    @Test
    void enable_active_rejected() {
        when(tenantMapper.selectById(1L)).thenReturn(tenant(UserAdminService.STATUS_ACTIVE));
        assertThrows(BusinessException.class, () -> service.enableTenant(1L, 99L));
    }

    @Test
    void approveAgent_pending_certified() {
        when(agentMapper.selectById(2L)).thenReturn(agent(UserAdminService.QUALIFY_PENDING));
        Agent result = service.approveAgent(2L, 99L);
        assertEquals(UserAdminService.QUALIFY_CERTIFIED, result.getQualifyStatus());
    }

    @Test
    void rejectAgent_emptyReason_rejected() {
        assertThrows(ValidationException.class, () -> service.rejectAgent(2L, "  ", 99L));
        verify(agentMapper, never()).updateById(any(Agent.class));
    }

    @Test
    void rejectAgent_validReason_failed() {
        when(agentMapper.selectById(2L)).thenReturn(agent(UserAdminService.QUALIFY_PENDING));
        Agent result = service.rejectAgent(2L, "材料不全", 99L);
        assertEquals(UserAdminService.QUALIFY_FAILED, result.getQualifyStatus());
        assertEquals("材料不全", result.getRejectReason());
    }

    @Test
    void rejectAgent_tooLongReason_rejected() {
        String tooLong = "x".repeat(UserAdminService.REJECT_REASON_MAX + 1);
        assertThrows(ValidationException.class, () -> service.rejectAgent(2L, tooLong, 99L));
    }
}
