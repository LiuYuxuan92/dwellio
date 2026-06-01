package com.rental.platform.useradmin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.rental.platform.common.audit.AuditService;
import com.rental.platform.common.exception.BusinessException;
import com.rental.platform.usercenter.entity.Agent;
import com.rental.platform.usercenter.entity.Tenant;
import com.rental.platform.usercenter.mapper.AgentMapper;
import com.rental.platform.usercenter.mapper.TenantMapper;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Property 17 的属性测试：账户状态禁用/启用往返（任务 17.2）。
 *
 * <p>Feature: house-rental-platform, Property 17: 账户状态禁用/启用往返——对"正常"账户禁用再启用后恢复"正常"
 * （可受理登录）；对"已禁用"或不存在账户禁用被拒且状态不变。</p>
 *
 * <p><b>Validates: Requirements 9.2, 9.3, 9.4</b></p>
 *
 * <h2>测试策略</h2>
 * <p>以 {@link UserAdminService} 为 SUT，mapper 桩回写状态。对"正常"账户执行 禁用→启用，断言最终回到"正常"；
 * 对任意非"正常"初始状态执行禁用，断言抛 {@link BusinessException} 且状态不变、不写库。</p>
 */
// Feature: house-rental-platform, Property 17: 账户状态禁用/启用往返
class AccountStatusRoundTripPropertyTest {

    @Property(tries = 200)
    void activeAccount_disableThenEnable_returnsToActive(@ForAll("ignored") boolean unused) {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AgentMapper agentMapper = mock(AgentMapper.class);
        AuditService audit = mock(AuditService.class);
        Tenant tenant = new Tenant();
        tenant.setId(1L);
        tenant.setStatus(UserAdminService.STATUS_ACTIVE);
        when(tenantMapper.selectById(1L)).thenReturn(tenant);
        when(tenantMapper.updateById(any(Tenant.class))).thenAnswer(inv -> {
            Tenant arg = inv.getArgument(0);
            tenant.setStatus(arg.getStatus());
            return 1;
        });

        UserAdminService service = new UserAdminService(tenantMapper, agentMapper, audit);
        service.disableTenant(1L, 99L);
        assertThat(tenant.getStatus()).isEqualTo(UserAdminService.STATUS_DISABLED);
        service.enableTenant(1L, 99L);
        assertThat(tenant.getStatus())
                .as("正常→禁用→启用须恢复正常")
                .isEqualTo(UserAdminService.STATUS_ACTIVE);
    }

    @Property(tries = 200)
    void nonActiveAccount_disable_rejected_unchanged(@ForAll("nonActiveStatuses") String status) {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AgentMapper agentMapper = mock(AgentMapper.class);
        AuditService audit = mock(AuditService.class);
        Tenant tenant = new Tenant();
        tenant.setId(1L);
        tenant.setStatus(status);
        when(tenantMapper.selectById(1L)).thenReturn(tenant);
        lenient().when(tenantMapper.updateById(any(Tenant.class))).thenReturn(1);

        UserAdminService service = new UserAdminService(tenantMapper, agentMapper, audit);
        assertThatThrownBy(() -> service.disableTenant(1L, 99L))
                .as("非正常账户禁用须被拒")
                .isInstanceOf(BusinessException.class);
        assertThat(tenant.getStatus()).as("被拒后状态不变").isEqualTo(status);
        verify(tenantMapper, never()).updateById(any(Tenant.class));
        verify(audit, never()).append(anyLong(), anyString(), anyString(), anyString(), anyString());
    }

    @Provide
    Arbitrary<Boolean> ignored() {
        return Arbitraries.of(true, false);
    }

    @Provide
    Arbitrary<String> nonActiveStatuses() {
        return Arbitraries.of(UserAdminService.STATUS_DISABLED, "UNKNOWN", "PENDING");
    }
}
