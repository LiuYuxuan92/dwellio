package com.rental.platform.usercenter.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 承租人（租客）实体，对应表 {@code tenant}。
 *
 * <p>手机号、真实姓名、身份证号为敏感字段，以加密形式（VARBINARY）持久化，
 * 实体层以 {@code byte[]} 承载密文，加解密由安全组件处理（任务 3.1）。</p>
 */
@TableName("tenant")
public class Tenant {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 微信 openid。 */
    private String openid;

    /** 手机号（加密存储，密文字节）。 */
    private byte[] phone;

    /** 昵称（1-20 字符）。 */
    private String nickname;

    /** 头像 URL。 */
    private String avatarUrl;

    /** 真实姓名（加密存储，密文字节）。 */
    private byte[] realname;

    /** 身份证号（加密存储，密文字节）。 */
    private byte[] idCard;

    /** 是否已实名（0/1）。 */
    private Boolean realnameVerified;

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

    public String getOpenid() {
        return openid;
    }

    public void setOpenid(String openid) {
        this.openid = openid;
    }

    public byte[] getPhone() {
        return phone;
    }

    public void setPhone(byte[] phone) {
        this.phone = phone;
    }

    public String getNickname() {
        return nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public void setAvatarUrl(String avatarUrl) {
        this.avatarUrl = avatarUrl;
    }

    public byte[] getRealname() {
        return realname;
    }

    public void setRealname(byte[] realname) {
        this.realname = realname;
    }

    public byte[] getIdCard() {
        return idCard;
    }

    public void setIdCard(byte[] idCard) {
        this.idCard = idCard;
    }

    public Boolean getRealnameVerified() {
        return realnameVerified;
    }

    public void setRealnameVerified(Boolean realnameVerified) {
        this.realnameVerified = realnameVerified;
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
