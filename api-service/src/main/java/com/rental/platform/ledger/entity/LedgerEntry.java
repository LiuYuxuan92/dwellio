package com.rental.platform.ledger.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 总账分录实体，对应表 {@code ledger_entry}（需求 14）。
 *
 * <p>幂等键 {@code (sourceType, sourceId, entryKind)} 唯一（DB 约束 uk_ledger_source），保证同一来源单据
 * 重复触发仅产生一条分录（需求 14.1/14.4）。{@code direction} 为收入/支出，{@code reversalOf} 非空表示
 * 冲正分录（需求 14.5）。金额/方向/来源写入后不可改、无物理删除。</p>
 */
@TableName("ledger_entry")
public class LedgerEntry {

    /** 方向：收入。 */
    public static final String DIRECTION_INCOME = "INCOME";

    /** 方向：支出。 */
    public static final String DIRECTION_EXPENSE = "EXPENSE";

    /** 分录类型：正常。 */
    public static final String KIND_NORMAL = "NORMAL";

    /** 分录类型：冲正。 */
    public static final String KIND_REVERSAL = "REVERSAL";

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 来源单据类型（PAYMENT/REFUND/COMMISSION/REVENUE...）。 */
    private String sourceType;

    /** 来源单据标识。 */
    private Long sourceId;

    /** 分录类型 NORMAL/REVERSAL。 */
    private String entryKind;

    /** 金额（0.01-999,999,999.99）。 */
    private BigDecimal amount;

    /** 方向 INCOME/EXPENSE。 */
    private String direction;

    /** 发生时间（精确到秒）。 */
    private LocalDateTime occurredAt;

    /** 是否已被冲正。 */
    private Boolean reversed;

    /** 冲正源分录 ID（null 表示正常分录）。 */
    private Long reversalOf;

    /** 创建时间。 */
    private LocalDateTime createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getSourceType() {
        return sourceType;
    }

    public void setSourceType(String sourceType) {
        this.sourceType = sourceType;
    }

    public Long getSourceId() {
        return sourceId;
    }

    public void setSourceId(Long sourceId) {
        this.sourceId = sourceId;
    }

    public String getEntryKind() {
        return entryKind;
    }

    public void setEntryKind(String entryKind) {
        this.entryKind = entryKind;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public String getDirection() {
        return direction;
    }

    public void setDirection(String direction) {
        this.direction = direction;
    }

    public LocalDateTime getOccurredAt() {
        return occurredAt;
    }

    public void setOccurredAt(LocalDateTime occurredAt) {
        this.occurredAt = occurredAt;
    }

    public Boolean getReversed() {
        return reversed;
    }

    public void setReversed(Boolean reversed) {
        this.reversed = reversed;
    }

    public Long getReversalOf() {
        return reversalOf;
    }

    public void setReversalOf(Long reversalOf) {
        this.reversalOf = reversalOf;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
