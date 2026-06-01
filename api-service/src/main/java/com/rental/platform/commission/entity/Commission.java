package com.rental.platform.commission.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 佣金实体，对应表 {@code commission}（需求 22）。
 *
 * <p>{@code orderId} 唯一，一笔订单至多一条佣金。佣金金额 = {@code baseAmount × rate}（HALF_UP 2 位）。
 * 状态见 {@link com.rental.platform.commission.CommissionStatus}。{@code settlementId} 非空表示已纳入唯一结算单
 * （一笔佣金不可纳入多张结算单，需求 16.5）。</p>
 */
@TableName("commission")
public class Commission {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 来源订单 ID（唯一）。 */
    private Long orderId;

    /** 归属经纪人 ID。 */
    private Long agentId;

    /** 成交金额（计算基数）。 */
    private BigDecimal baseAmount;

    /** 佣金比例（0-1）。 */
    private BigDecimal rate;

    /** 佣金金额（HALF_UP，2 位）。 */
    private BigDecimal amount;

    /** 状态 PENDING_SETTLE/SETTLED/REVERSED。 */
    private String status;

    /** 所属结算单 ID（NULL 或唯一归属）。 */
    private Long settlementId;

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

    public Long getOrderId() {
        return orderId;
    }

    public void setOrderId(Long orderId) {
        this.orderId = orderId;
    }

    public Long getAgentId() {
        return agentId;
    }

    public void setAgentId(Long agentId) {
        this.agentId = agentId;
    }

    public BigDecimal getBaseAmount() {
        return baseAmount;
    }

    public void setBaseAmount(BigDecimal baseAmount) {
        this.baseAmount = baseAmount;
    }

    public BigDecimal getRate() {
        return rate;
    }

    public void setRate(BigDecimal rate) {
        this.rate = rate;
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

    public Long getSettlementId() {
        return settlementId;
    }

    public void setSettlementId(Long settlementId) {
        this.settlementId = settlementId;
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
