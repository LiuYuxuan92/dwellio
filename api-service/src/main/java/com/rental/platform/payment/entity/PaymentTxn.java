package com.rental.platform.payment.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 支付流水实体，对应表 {@code payment_txn}（需求 19）。
 *
 * <p>{@code platformNo}（平台流水号）与 {@code channelNo}（渠道交易号）各自唯一且一对一（需求 19.4）。
 * {@code callbackProcessed} 为回调幂等标记，保证重复回调仅处理一次（需求 4.9/19.5）。</p>
 */
@TableName("payment_txn")
public class PaymentTxn {

    /** 流水状态：待支付。 */
    public static final String STATUS_PENDING_PAY = "PENDING_PAY";

    /** 流水状态：已支付。 */
    public static final String STATUS_PAID = "PAID";

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 平台支付流水号（唯一）。 */
    private String platformNo;

    /** 外部渠道交易号（唯一，与 platformNo 一对一）。 */
    private String channelNo;

    /** 订单 ID。 */
    private Long orderId;

    /** 支付金额。 */
    private BigDecimal amount;

    /** 状态 PENDING_PAY/PAID。 */
    private String status;

    /** 回调是否已处理（幂等标记）。 */
    private Boolean callbackProcessed;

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

    public Boolean getCallbackProcessed() {
        return callbackProcessed;
    }

    public void setCallbackProcessed(Boolean callbackProcessed) {
        this.callbackProcessed = callbackProcessed;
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
