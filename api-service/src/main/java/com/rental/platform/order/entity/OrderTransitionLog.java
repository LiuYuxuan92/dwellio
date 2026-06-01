package com.rental.platform.order.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 订单状态流转日志实体（append-only），对应表 {@code order_transition_log}（需求 21.7）。
 *
 * <p>每次订单状态流转成功后追加一条，记录操作人、流转前/后状态与时间戳（精确到秒）。
 * 仅追加、不修改、不删除（与审计同源的不可篡改约束）。</p>
 */
@TableName("order_transition_log")
public class OrderTransitionLog {

    /** 订单类型：租赁。 */
    public static final String TYPE_RENTAL = "RENTAL";

    /** 订单类型：二手交易。 */
    public static final String TYPE_RESALE = "RESALE";

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 订单 ID。 */
    private Long orderId;

    /** 订单类型 RENTAL/RESALE。 */
    private String orderType;

    /** 操作人标识。 */
    private Long operatorId;

    /** 流转前状态（建单时为 null）。 */
    private String fromState;

    /** 流转后状态。 */
    private String toState;

    /** 流转时间戳（精确到秒）。 */
    private LocalDateTime ts;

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

    public String getOrderType() {
        return orderType;
    }

    public void setOrderType(String orderType) {
        this.orderType = orderType;
    }

    public Long getOperatorId() {
        return operatorId;
    }

    public void setOperatorId(Long operatorId) {
        this.operatorId = operatorId;
    }

    public String getFromState() {
        return fromState;
    }

    public void setFromState(String fromState) {
        this.fromState = fromState;
    }

    public String getToState() {
        return toState;
    }

    public void setToState(String toState) {
        this.toState = toState;
    }

    public LocalDateTime getTs() {
        return ts;
    }

    public void setTs(LocalDateTime ts) {
        this.ts = ts;
    }
}
