package com.rental.platform.commission.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 结算单实体，对应表 {@code settlement_sheet}（需求 16/22）。
 *
 * <p>一单对应唯一一名经纪人（{@code (agentId, period)} 唯一）。{@code totalAmount} = 纳入的佣金金额之和
 * （需求 16.5/22.2）。状态见 {@link #STATUS_PENDING_PAYOUT}/{@link #STATUS_PAID_OUT}。</p>
 */
@TableName("settlement_sheet")
public class SettlementSheet {

    /** 状态：待发放。 */
    public static final String STATUS_PENDING_PAYOUT = "PENDING_PAYOUT";

    /** 状态：已发放。 */
    public static final String STATUS_PAID_OUT = "PAID_OUT";

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 经纪人 ID。 */
    private Long agentId;

    /** 结算周期（如 2024-01）。 */
    private String period;

    /** 应结金额（= 明细金额之和）。 */
    private BigDecimal totalAmount;

    /** 状态 PENDING_PAYOUT/PAID_OUT。 */
    private String status;

    /** 创建时间。 */
    private LocalDateTime createdAt;

    /** 发放时间。 */
    private LocalDateTime paidAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getAgentId() {
        return agentId;
    }

    public void setAgentId(Long agentId) {
        this.agentId = agentId;
    }

    public String getPeriod() {
        return period;
    }

    public void setPeriod(String period) {
        this.period = period;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public void setTotalAmount(BigDecimal totalAmount) {
        this.totalAmount = totalAmount;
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

    public LocalDateTime getPaidAt() {
        return paidAt;
    }

    public void setPaidAt(LocalDateTime paidAt) {
        this.paidAt = paidAt;
    }
}
