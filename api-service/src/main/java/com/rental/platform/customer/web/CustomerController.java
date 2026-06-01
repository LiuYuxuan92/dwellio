package com.rental.platform.customer.web;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.rental.platform.common.web.ApiResponse;
import com.rental.platform.customer.CustomerService;
import com.rental.platform.customer.entity.Ticket;

/**
 * 客服控制器（需求 4.6/4.7），暴露在线咨询与投诉工单端点。
 */
@RestController
@RequestMapping("/customer")
public class CustomerController {

    private final CustomerService customerService;

    public CustomerController(CustomerService customerService) {
        this.customerService = customerService;
    }

    /** 创建投诉工单（需求 4.7）。 */
    @PostMapping("/tickets")
    public ApiResponse<Ticket> createTicket(@RequestBody TicketBody body) {
        return ApiResponse.success(customerService.createTicket(body.getTenantId(), body.getContent()));
    }

    /** 创建在线咨询会话（需求 4.6）。 */
    @PostMapping("/consultations")
    public ApiResponse<String> openConsultation(@RequestBody ConsultBody body) {
        return ApiResponse.success(customerService.openConsultation(body.getTenantId(), body.getTargetId()));
    }

    /** 工单请求体。 */
    public static class TicketBody {
        private Long tenantId;
        private String content;

        public Long getTenantId() {
            return tenantId;
        }

        public void setTenantId(Long tenantId) {
            this.tenantId = tenantId;
        }

        public String getContent() {
            return content;
        }

        public void setContent(String content) {
            this.content = content;
        }
    }

    /** 咨询请求体。 */
    public static class ConsultBody {
        private Long tenantId;
        private Long targetId;

        public Long getTenantId() {
            return tenantId;
        }

        public void setTenantId(Long tenantId) {
            this.tenantId = tenantId;
        }

        public Long getTargetId() {
            return targetId;
        }

        public void setTargetId(Long targetId) {
            this.targetId = targetId;
        }
    }
}
