package com.rental.platform.usercenter.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 经纪人（中介）实体，对应表 {@code agent}。
 *
 * <p>联系电话为敏感字段，以加密形式（VARBINARY）持久化，实体层以 {@code byte[]}
 * 承载密文，加解密由安全组件处理（任务 3.1）。</p>
 */
@TableName("agent")
public class Agent {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 姓名（1-50 字符）。 */
    private String name;

    /** 工号（系统内唯一，1-50）。 */
    private String staffNo;

    /** 门店（≤100 字符）。 */
    private String store;

    /** 资格证号（系统内唯一，1-50）。 */
    private String certNo;

    /** 联系电话（加密存储，密文字节）。 */
    private byte[] phone;

    /** 个人简介（≤500 字符）。 */
    private String bio;

    /** 头像 URL。 */
    private String avatarUrl;

    /** 资质状态 PENDING_AUDIT/CERTIFIED/AUDIT_FAILED。 */
    private String qualifyStatus;

    /** 驳回原因。 */
    private String rejectReason;

    /** 账户状态 ACTIVE/DISABLED。 */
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

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getStaffNo() {
        return staffNo;
    }

    public void setStaffNo(String staffNo) {
        this.staffNo = staffNo;
    }

    public String getStore() {
        return store;
    }

    public void setStore(String store) {
        this.store = store;
    }

    public String getCertNo() {
        return certNo;
    }

    public void setCertNo(String certNo) {
        this.certNo = certNo;
    }

    public byte[] getPhone() {
        return phone;
    }

    public void setPhone(byte[] phone) {
        this.phone = phone;
    }

    public String getBio() {
        return bio;
    }

    public void setBio(String bio) {
        this.bio = bio;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public void setAvatarUrl(String avatarUrl) {
        this.avatarUrl = avatarUrl;
    }

    public String getQualifyStatus() {
        return qualifyStatus;
    }

    public void setQualifyStatus(String qualifyStatus) {
        this.qualifyStatus = qualifyStatus;
    }

    public String getRejectReason() {
        return rejectReason;
    }

    public void setRejectReason(String rejectReason) {
        this.rejectReason = rejectReason;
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
