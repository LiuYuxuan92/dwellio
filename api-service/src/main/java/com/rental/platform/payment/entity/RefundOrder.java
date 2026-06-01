package com.rental.platform.payment.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 退款单实体，对应表 {@code refund_order}（需求 4.4/4.10/19.6）。
 *
 * <p>{@code orderId} 唯一，防止同一订单重复退款（需求 4.10）。</p>
 */
@TableName("refund_order")
public class RefundOrder {

    /** 退款状态：退款处理中。 */
    public static final String STATUS_REFUNDING = "REFUNDING";

    /** 退款状态：已退款。 */
    public static final String STATUS_REFUNDED = "REFUNDED";

    /** 退款状态：退款失败。 */
    public static final String STATUS_REFUND_FAILED = "REFUND_FAILED";

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 关联支付流水 ID。 */
    private Long paymentTxnId;

    /** 订单 ID（唯一，防重复退款）。 */
    private Long orderId;

    /** 退款金额。 */
    private BigDecimal amount;

    /** 状态 REFUNDING/REFUNDED/REFUND_FAILED。 */
    private String status;

    /** 创建时间。 */
    private LocalDateTime createdAt;

    /** 更新时间。 */
    private LocalDateTime updatedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getPaymentTxnId() {
        return paymentTxnId;
    }

    public void setPaymentTxnId(Long paymentTxnId) {
        this.paymentTxnId = paymentTxnId;
    }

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

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
