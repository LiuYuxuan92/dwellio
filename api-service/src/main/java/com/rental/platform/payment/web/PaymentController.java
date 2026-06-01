package com.rental.platform.payment.web;

import java.math.BigDecimal;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rental.platform.common.pagination.PageResult;
import com.rental.platform.common.web.ApiResponse;
import com.rental.platform.payment.PaymentService;
import com.rental.platform.payment.entity.PaymentTxn;
import com.rental.platform.payment.entity.RefundOrder;

/**
 * 支付控制器（需求 4/19），暴露以下端点：
 *
 * <table border="1">
 *   <caption>支付端点</caption>
 *   <tr><th>方法</th><th>路径</th><th>说明</th><th>需求</th></tr>
 *   <tr><td>POST</td><td>{@code /pay/prepay}</td><td>预支付参数生成</td><td>4.1</td></tr>
 *   <tr><td>POST</td><td>{@code /pay/callback}</td><td>渠道回调（验签+幂等）</td><td>4.2/4.3/4.9</td></tr>
 *   <tr><td>POST</td><td>{@code /pay/refund}</td><td>退款（前置条件校验）</td><td>4.4/4.10/19.6</td></tr>
 *   <tr><td>GET</td><td>{@code /pay/records}</td><td>支付记录分页（≤20/页）</td><td>4.5</td></tr>
 * </table>
 */
@RestController
@RequestMapping("/pay")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    /** 预支付（需求 4.1）。 */
    @PostMapping("/prepay")
    public ApiResponse<PaymentService.PrepayResult> prepay(@RequestBody PrepayBody body) {
        return ApiResponse.success(paymentService.prepay(body.getOrderId(), body.getAmount()));
    }

    /** 渠道回调（需求 4.2/4.3/4.9）。 */
    @PostMapping("/callback")
    public ApiResponse<PaymentService.CallbackResult> callback(@RequestBody CallbackBody body) {
        return ApiResponse.success(paymentService.handleCallback(
                body.getPlatformNo(), body.getChannelNo(), body.getPayload(), body.getSignature()));
    }

    /** 退款（需求 4.4/4.10/19.6）。 */
    @PostMapping("/refund")
    public ApiResponse<RefundOrder> refund(@RequestBody RefundBody body) {
        return ApiResponse.success(paymentService.refund(body.getOrderId(), body.getAmount()));
    }

    /** 支付记录分页（需求 4.5）。 */
    @GetMapping("/records")
    public ApiResponse<PageResult<PaymentTxn>> records(
            @RequestParam(value = "orderId", required = false) Long orderId,
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "size", required = false) Integer size) {
        return ApiResponse.success(paymentService.listRecords(orderId, page, size));
    }

    /** 预支付请求体。 */
    public static class PrepayBody {
        private Long orderId;
        private BigDecimal amount;

        public Long getOrderId() {
            return orderId;
        }

        public void setOrderId(Long orderId) {
            this.orderId = orderId;
        }

        public BigDecimal getAmount() {
            return amount;
        }

        public void setAmount(BigDecimal amount) {
            this.amount = amount;
        }
    }

    /** 回调请求体。 */
    public static class CallbackBody {
        private String platformNo;
        private String channelNo;
        private String payload;
        private String signature;

        public String getPlatformNo() {
            return platformNo;
        }

        public void setPlatformNo(String platformNo) {
            this.platformNo = platformNo;
        }

        public String getChannelNo() {
            return channelNo;
        }

        public void setChannelNo(String channelNo) {
            this.channelNo = channelNo;
        }

        public String getPayload() {
            return payload;
        }

        public void setPayload(String payload) {
            this.payload = payload;
        }

        public String getSignature() {
            return signature;
        }

        public void setSignature(String signature) {
            this.signature = signature;
        }
    }

    /** 退款请求体。 */
    public static class RefundBody {
        private Long orderId;
        private BigDecimal amount;

        public Long getOrderId() {
            return orderId;
        }

        public void setOrderId(Long orderId) {
            this.orderId = orderId;
        }

        public BigDecimal getAmount() {
            return amount;
        }

        public void setAmount(BigDecimal amount) {
            this.amount = amount;
        }
    }
}
