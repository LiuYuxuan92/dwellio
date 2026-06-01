package com.rental.platform.contract.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 合同实体，对应表 {@code contract}（需求 11/20）。
 *
 * <p>{@code signDeadline} = 生成时刻 + 7 自然日，用于失效判定（需求 20.5）。状态见
 * {@link com.rental.platform.contract.ContractStatus}。</p>
 */
@TableName("contract")
public class Contract {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 关联订单 ID。 */
    private Long orderId;

    /** 合同模板 ID。 */
    private String templateId;

    /** 状态 PENDING_SIGN/SIGNED/EFFECTIVE/ARCHIVED/EXPIRED。 */
    private String status;

    /** 合同文件 URL。 */
    private String fileUrl;

    /** 生成时间。 */
    private LocalDateTime genTime;

    /** 签署有效期（gen + 7 自然日）。 */
    private LocalDateTime signDeadline;

    /** 归档时间。 */
    private LocalDateTime archivedAt;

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

    public String getTemplateId() {
        return templateId;
    }

    public void setTemplateId(String templateId) {
        this.templateId = templateId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getFileUrl() {
        return fileUrl;
    }

    public void setFileUrl(String fileUrl) {
        this.fileUrl = fileUrl;
    }

    public LocalDateTime getGenTime() {
        return genTime;
    }

    public void setGenTime(LocalDateTime genTime) {
        this.genTime = genTime;
    }

    public LocalDateTime getSignDeadline() {
        return signDeadline;
    }

    public void setSignDeadline(LocalDateTime signDeadline) {
        this.signDeadline = signDeadline;
    }

    public LocalDateTime getArchivedAt() {
        return archivedAt;
    }

    public void setArchivedAt(LocalDateTime archivedAt) {
        this.archivedAt = archivedAt;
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
