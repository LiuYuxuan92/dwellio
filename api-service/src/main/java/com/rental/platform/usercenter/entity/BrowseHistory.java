package com.rental.platform.usercenter.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 承租人历史浏览记录实体，对应表 {@code browse_history}。
 *
 * <p>记录承租人浏览过的房源，用于用户中心「历史浏览记录」分页列表（需求 1.7）。
 * 同一 (承租人, 房源) 的多次浏览以 {@code viewed_at} 反映最近一次浏览时刻，
 * 由唯一索引 {@code (tenant_id, listing_id)} 配合「存在即更新浏览时间」保证不重复堆积。</p>
 */
@TableName("browse_history")
public class BrowseHistory {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 承租人 ID。 */
    private Long tenantId;

    /** 房源 ID。 */
    private Long listingId;

    /** 最近一次浏览时间。 */
    private LocalDateTime viewedAt;

    /** 创建时间。 */
    private LocalDateTime createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getTenantId() {
        return tenantId;
    }

    public void setTenantId(Long tenantId) {
        this.tenantId = tenantId;
    }

    public Long getListingId() {
        return listingId;
    }

    public void setListingId(Long listingId) {
        this.listingId = listingId;
    }

    public LocalDateTime getViewedAt() {
        return viewedAt;
    }

    public void setViewedAt(LocalDateTime viewedAt) {
        this.viewedAt = viewedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
