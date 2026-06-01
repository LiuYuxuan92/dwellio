package com.rental.platform.notification.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 消息实体，对应表 {@code notification}。
 *
 * <p>三渠道：IN_APP（站内信）/SMS（短信）/SUBSCRIBE（订阅消息）；失败递增重试最多 3 次，
 * 超限标记失败并留档（需求 18.3/18.5/18.6）。</p>
 */
@TableName("notification")
public class Notification {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 接收人标识。 */
    private Long receiverId;

    /** 渠道 IN_APP/SMS/SUBSCRIBE。 */
    private String channel;

    /** 内容（短信 ≤500）。 */
    private String content;

    /** 事件类型。 */
    private String eventType;

    /** 状态 SUCCESS/FAILED/RETRYING。 */
    private String status;

    /** 已重试次数。 */
    private Integer retryCount;

    /** 失败原因。 */
    private String failReason;

    /** 发送时间。 */
    private LocalDateTime sendTime;

    /** 创建时间。 */
    private LocalDateTime createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getReceiverId() {
        return receiverId;
    }

    public void setReceiverId(Long receiverId) {
        this.receiverId = receiverId;
    }

    public String getChannel() {
        return channel;
    }

    public void setChannel(String channel) {
        this.channel = channel;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Integer getRetryCount() {
        return retryCount;
    }

    public void setRetryCount(Integer retryCount) {
        this.retryCount = retryCount;
    }

    public String getFailReason() {
        return failReason;
    }

    public void setFailReason(String failReason) {
        this.failReason = failReason;
    }

    public LocalDateTime getSendTime() {
        return sendTime;
    }

    public void setSendTime(LocalDateTime sendTime) {
        this.sendTime = sendTime;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
