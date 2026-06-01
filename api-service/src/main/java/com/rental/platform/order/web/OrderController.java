package com.rental.platform.order.web;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rental.platform.common.pagination.PageResult;
import com.rental.platform.common.web.ApiResponse;
import com.rental.platform.order.OrderService;
import com.rental.platform.order.entity.RentalOrder;

/**
 * 订单控制器（需求 8/11/21），暴露以下端点：
 *
 * <table border="1">
 *   <caption>订单端点</caption>
 *   <tr><th>方法</th><th>路径</th><th>说明</th><th>需求</th></tr>
 *   <tr><td>POST</td><td>{@code /orders/from-viewing/{viewingId}}</td><td>带看成交建单</td><td>8.1/8.2</td></tr>
 *   <tr><td>POST</td><td>{@code /orders/{id}/transition}</td><td>状态流转（仅直接后继）</td><td>21.2/21.3/21.4</td></tr>
 *   <tr><td>GET</td><td>{@code /agent/orders}</td><td>经纪人订单列表</td><td>8.3</td></tr>
 *   <tr><td>GET</td><td>{@code /admin/orders}</td><td>后台订单分页（标签/时间/经纪人）</td><td>11.1</td></tr>
 *   <tr><td>GET</td><td>{@code /admin/orders/{id}}</td><td>订单详情</td><td>11.2/11.3</td></tr>
 * </table>
 */
@RestController
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    /** 带看成交建单（需求 8.1/8.2）。 */
    @PostMapping("/orders/from-viewing/{viewingId}")
    public ApiResponse<RentalOrder> createFromViewing(@PathVariable("viewingId") Long viewingId,
                                                      @RequestBody CreateOrderBody body) {
        return ApiResponse.success(orderService.createFromViewing(
                viewingId, body.getAgentId(), body.getTenantId(), body.getListingId(), body.getAmount()));
    }

    /** 订单状态流转（需求 21.2/21.3/21.4）。 */
    @PostMapping("/orders/{id}/transition")
    public ApiResponse<RentalOrder> transition(@PathVariable("id") Long id,
                                               @RequestBody TransitionBody body) {
        return ApiResponse.success(orderService.transition(id, body.getTarget(), body.getOperatorId()));
    }

    /** 经纪人订单列表（需求 8.3）。 */
    @GetMapping("/agent/orders")
    public ApiResponse<PageResult<RentalOrder>> listByAgent(
            @RequestParam("agentId") Long agentId,
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "size", required = false) Integer size) {
        return ApiResponse.success(orderService.listByAgent(agentId, page, size));
    }

    /** 后台订单分页（需求 11.1）。 */
    @GetMapping("/admin/orders")
    public ApiResponse<PageResult<RentalOrder>> listForAdmin(
            @RequestParam(value = "label", required = false) String label,
            @RequestParam(value = "agentId", required = false) Long agentId,
            @RequestParam(value = "start", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam(value = "end", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end,
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "size", required = false) Integer size) {
        return ApiResponse.success(orderService.listForAdmin(label, agentId, start, end, page, size));
    }

    /** 订单详情（需求 11.2/11.3）。 */
    @GetMapping("/admin/orders/{id}")
    public ApiResponse<RentalOrder> detail(@PathVariable("id") Long id) {
        return ApiResponse.success(orderService.getDetail(id));
    }

    /** 建单请求体。 */
    public static class CreateOrderBody {
        private Long agentId;
        private Long tenantId;
        private Long listingId;
        private BigDecimal amount;

        public Long getAgentId() {
            return agentId;
        }

        public void setAgentId(Long agentId) {
            this.agentId = agentId;
        }

        public Long getTenantId() {
            return tenantId;
        }

        public void setTenantId(Long tenantId) {
            this.tenantId = tenantId;
        }

        public Long getListingId() {
            return listingId;
        }

        public void setListingId(Long listingId) {
            this.listingId = listingId;
        }

        public BigDecimal getAmount() {
            return amount;
        }

        public void setAmount(BigDecimal amount) {
            this.amount = amount;
        }
    }

    /** 状态流转请求体。 */
    public static class TransitionBody {
        private String target;
        private Long operatorId;

        public String getTarget() {
            return target;
        }

        public void setTarget(String target) {
            this.target = target;
        }

        public Long getOperatorId() {
            return operatorId;
        }

        public void setOperatorId(Long operatorId) {
            this.operatorId = operatorId;
        }
    }
}
