package com.rental.platform.common.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 审计日志实体（只追加 append-only），对应表 {@code audit_log}。
 *
 * <p>记录账户状态变更、权限变更、订单状态流转等事件的操作人、操作时间（精确到秒）、
 * 变更前/后状态；应用层禁止 UPDATE/DELETE（需求 9.8/13.5/21.7）。</p>
 */
@TableName("audit_log")
public class AuditLog {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 操作人标识。 */
    private Long operatorId;

    /** 操作类型。 */
    private String action;

    /** 操作对象标识。 */
    private String target;

    /** 变更前状态。 */
    private String beforeState;

    /** 变更后状态。 */
    private String afterState;

    /** 操作时间（精确到秒）。 */
    private LocalDateTime opTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getOperatorId() {
        return operatorId;
    }

    public void setOperatorId(Long operatorId) {
        this.operatorId = operatorId;
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public String getTarget() {
        return target;
    }

    public void setTarget(String target) {
        this.target = target;
    }

    public String getBeforeState() {
        return beforeState;
    }

    public void setBeforeState(String beforeState) {
        this.beforeState = beforeState;
    }

    public String getAfterState() {
        return afterState;
    }

    public void setAfterState(String afterState) {
        this.afterState = afterState;
    }

    public LocalDateTime getOpTime() {
        return opTime;
    }

    public void setOpTime(LocalDateTime opTime) {
        this.opTime = opTime;
    }
}
