package com.rental.platform.viewing.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 带看记录实体，对应表 {@code viewing}。
 *
 * <p>承租人预约看房后生成；状态字段取值见 {@link com.rental.platform.viewing.ViewingStatus}，
 * 状态流转由 {@link com.rental.platform.viewing.ViewingStateMachine} 守卫（需求 3/7）。</p>
 */
@TableName("viewing")
public class Viewing {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 房源 ID。 */
    private Long listingId;

    /** 归属经纪人 ID。 */
    private Long agentId;

    /** 承租人 ID。 */
    private Long tenantId;

    /** 期望看房时间。 */
    private LocalDateTime expectTime;

    /** 状态 PENDING_CONFIRM/CONFIRMED/COMPLETED/CANCELLED/FOLLOW_UP。 */
    private String status;

    /** 带看结果 DEAL/NO_DEAL/UNDECIDED。 */
    private String dealResult;

    /** 带看反馈（1-1000 字符）。 */
    private String feedback;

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

    public Long getTenantId() {
        return tenantId;
    }

    public void setTenantId(Long tenantId) {
        this.tenantId = tenantId;
    }

    public LocalDateTime getExpectTime() {
        return expectTime;
    }

    public void setExpectTime(LocalDateTime expectTime) {
        this.expectTime = expectTime;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getDealResult() {
        return dealResult;
    }

    public void setDealResult(String dealResult) {
        this.dealResult = dealResult;
    }

    public String getFeedback() {
        return feedback;
    }

    public void setFeedback(String feedback) {
        this.feedback = feedback;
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
