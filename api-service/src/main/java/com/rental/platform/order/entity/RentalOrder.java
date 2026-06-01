package com.rental.platform.order.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 租赁订单实体，对应表 {@code rental_order}。
 *
 * <p>{@code contractEnterTime} 记录进入签约阶段时刻，用于 72h 签约超时判定（需求 11.6）。
 * 成交金额使用 {@link BigDecimal}（0.01-99,999,999.99）。状态见订单状态机（需求 21）。</p>
 */
@TableName("rental_order")
public class RentalOrder {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 来源带看 ID。 */
    private Long viewingId;

    /** 归属经纪人 ID。 */
    private Long agentId;

    /** 承租人 ID。 */
    private Long tenantId;

    /** 房源 ID。 */
    private Long listingId;

    /** 成交金额（0.01-99,999,999.99）。 */
    private BigDecimal amount;

    /** 状态（订单状态机）。 */
    private String status;

    /** 成交时间（精确到秒）。 */
    private LocalDateTime dealTime;

    /** 进入签约阶段时刻（用于 72h 超时）。 */
    private LocalDateTime contractEnterTime;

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

    public Long getViewingId() {
        return viewingId;
    }

    public void setViewingId(Long viewingId) {
        this.viewingId = viewingId;
    }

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

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDateTime getDealTime() {
        return dealTime;
    }

    public void setDealTime(LocalDateTime dealTime) {
        this.dealTime = dealTime;
    }

    public LocalDateTime getContractEnterTime() {
        return contractEnterTime;
    }

    public void setContractEnterTime(LocalDateTime contractEnterTime) {
        this.contractEnterTime = contractEnterTime;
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
