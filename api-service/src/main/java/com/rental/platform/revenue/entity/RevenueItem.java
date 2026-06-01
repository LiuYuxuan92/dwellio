package com.rental.platform.revenue.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 收入记录实体，对应表 {@code revenue_item}（需求 23）。
 *
 * <p>{@code category} 为盈利项类别（房租收入/店面收入/二手交易佣金/自定义）。{@code storeId} 仅店面收入使用。
 * 金额落在大额域（0.01-999,999,999.99）。</p>
 */
@TableName("revenue_item")
public class RevenueItem {

    /** 盈利项类别：房租收入。 */
    public static final String CATEGORY_RENTAL = "房租收入";

    /** 盈利项类别：店面收入。 */
    public static final String CATEGORY_STOREFRONT = "店面收入";

    /** 盈利项类别：二手交易佣金。 */
    public static final String CATEGORY_RESALE_COMMISSION = "二手交易佣金";

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 盈利项类别。 */
    private String category;

    /** 来源单据标识。 */
    private Long sourceId;

    /** 金额（0.01-999,999,999.99）。 */
    private BigDecimal amount;

    /** 发生时间。 */
    private LocalDateTime occurredAt;

    /** 来源门店标识（店面收入用）。 */
    private Long storeId;

    /** 创建时间。 */
    private LocalDateTime createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public Long getSourceId() {
        return sourceId;
    }

    public void setSourceId(Long sourceId) {
        this.sourceId = sourceId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public LocalDateTime getOccurredAt() {
        return occurredAt;
    }

    public void setOccurredAt(LocalDateTime occurredAt) {
        this.occurredAt = occurredAt;
    }

    public Long getStoreId() {
        return storeId;
    }

    public void setStoreId(Long storeId) {
        this.storeId = storeId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
