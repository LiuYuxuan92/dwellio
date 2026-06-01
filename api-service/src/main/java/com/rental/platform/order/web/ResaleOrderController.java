package com.rental.platform.order.web;

import java.math.BigDecimal;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.rental.platform.common.web.ApiResponse;
import com.rental.platform.order.ResaleOrderService;
import com.rental.platform.order.entity.ResaleOrder;

/**
 * 二手交易订单控制器（需求 24，可选业务），暴露创建与状态流转端点。
 */
@RestController
@RequestMapping("/orders/resale")
public class ResaleOrderController {

    private final ResaleOrderService resaleOrderService;

    public ResaleOrderController(ResaleOrderService resaleOrderService) {
        this.resaleOrderService = resaleOrderService;
    }

    /** 创建二手交易订单（需求 24.1/24.2）。 */
    @PostMapping
    public ApiResponse<ResaleOrder> create(@RequestBody CreateBody body) {
        return ApiResponse.success(resaleOrderService.create(
                body.getBuyerId(), body.getSellerId(), body.getListingId(),
                body.getAgentId(), body.getAmount()));
    }

    /** 推进二手交易订单状态（需求 24.4）。 */
    @PostMapping("/transition")
    public ApiResponse<ResaleOrder> transition(@RequestBody TransitionBody body) {
        return ApiResponse.success(resaleOrderService.transition(
                body.getOrderId(), body.getTarget(), body.getOperatorId(),
                body.getAgentRate(), body.getPlatformRate()));
    }

    /** 创建请求体。 */
    public static class CreateBody {
        private Long buyerId;
        private Long sellerId;
        private Long listingId;
        private Long agentId;
        private BigDecimal amount;

        public Long getBuyerId() {
            return buyerId;
        }

        public void setBuyerId(Long buyerId) {
            this.buyerId = buyerId;
        }

        public Long getSellerId() {
            return sellerId;
        }

        public void setSellerId(Long sellerId) {
            this.sellerId = sellerId;
        }

        public Long getListingId() {
            return listingId;
        }

        public void setListingId(Long listingId) {
            this.listingId = listingId;
        }

        public Long getAgentId() {
            return agentId;
        }

        public void setAgentId(Long agentId) {
            this.agentId = agentId;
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
        private Long orderId;
        private String target;
        private Long operatorId;
        private BigDecimal agentRate;
        private BigDecimal platformRate;

        public Long getOrderId() {
            return orderId;
        }

        public void setOrderId(Long orderId) {
            this.orderId = orderId;
        }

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

        public BigDecimal getAgentRate() {
            return agentRate;
        }

        public void setAgentRate(BigDecimal agentRate) {
            this.agentRate = agentRate;
        }

        public BigDecimal getPlatformRate() {
            return platformRate;
        }

        public void setPlatformRate(BigDecimal platformRate) {
            this.platformRate = platformRate;
        }
    }
}
