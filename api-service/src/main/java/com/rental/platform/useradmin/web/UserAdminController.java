package com.rental.platform.useradmin.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rental.platform.common.pagination.PageResult;
import com.rental.platform.common.web.ApiResponse;
import com.rental.platform.useradmin.UserAdminService;
import com.rental.platform.usercenter.entity.Agent;
import com.rental.platform.usercenter.entity.Tenant;

/**
 * 用户管理控制器（需求 9），暴露账户分页/禁用/启用与经纪人资质审核端点。
 */
@RestController
@RequestMapping("/admin/users")
public class UserAdminController {

    private final UserAdminService userAdminService;

    public UserAdminController(UserAdminService userAdminService) {
        this.userAdminService = userAdminService;
    }

    /** 承租人账户分页（需求 9.1）。 */
    @GetMapping("/tenants")
    public ApiResponse<PageResult<Tenant>> pageTenants(
            @RequestParam(value = "nickname", required = false) String nickname,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "size", required = false) Integer size) {
        return ApiResponse.success(userAdminService.pageTenants(nickname, status, page, size));
    }

    /** 禁用承租人账户（需求 9.2）。 */
    @PostMapping("/tenants/{id}/disable")
    public ApiResponse<Tenant> disable(@PathVariable("id") Long id,
                                       @RequestParam("operatorId") Long operatorId) {
        return ApiResponse.success(userAdminService.disableTenant(id, operatorId));
    }

    /** 启用承租人账户（需求 9.3）。 */
    @PostMapping("/tenants/{id}/enable")
    public ApiResponse<Tenant> enable(@PathVariable("id") Long id,
                                      @RequestParam("operatorId") Long operatorId) {
        return ApiResponse.success(userAdminService.enableTenant(id, operatorId));
    }

    /** 经纪人资质审核通过（需求 9.5）。 */
    @PostMapping("/agents/{id}/approve")
    public ApiResponse<Agent> approveAgent(@PathVariable("id") Long id,
                                           @RequestParam("operatorId") Long operatorId) {
        return ApiResponse.success(userAdminService.approveAgent(id, operatorId));
    }

    /** 经纪人资质驳回（需求 9.6）。 */
    @PostMapping("/agents/{id}/reject")
    public ApiResponse<Agent> rejectAgent(@PathVariable("id") Long id,
                                          @RequestParam("operatorId") Long operatorId,
                                          @RequestBody RejectBody body) {
        return ApiResponse.success(userAdminService.rejectAgent(id, body == null ? null : body.getReason(), operatorId));
    }

    /** 驳回请求体。 */
    public static class RejectBody {
        private String reason;

        public String getReason() {
            return reason;
        }

        public void setReason(String reason) {
            this.reason = reason;
        }
    }
}
