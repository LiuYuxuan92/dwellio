package com.rental.platform.listing.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 房源实体，对应表 {@code listing}。
 *
 * <p>{@code images} 为 JSON 列（图片 URL 数组 1-20 张），此处以原始 JSON 字符串承载，
 * 业务层负责序列化/反序列化（或后续配置 JSON 类型处理器）。月租金使用
 * {@link BigDecimal} 保证 0.01 元精度。</p>
 */
@TableName("listing")
public class Listing {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 归属经纪人 ID。 */
    private Long agentId;

    /** 标题。 */
    private String title;

    /** 小区名。 */
    private String community;

    /** 地址。 */
    private String address;

    /** 区域。 */
    private String district;

    /** 经度。 */
    private BigDecimal lng;

    /** 纬度。 */
    private BigDecimal lat;

    /** 户型。 */
    private String layout;

    /** 租赁类型。 */
    private String rentType;

    /** 月租金（0.01-9,999,999.99）。 */
    private BigDecimal price;

    /** 描述（≤2000 字符）。 */
    private String description;

    /** 图片 URL 数组（JSON，1-20 张）。 */
    private String images;

    /** 状态 PENDING_AUDIT/ON_RENT/REJECTED/OFFLINE。 */
    private String status;

    /** 驳回/下架原因。 */
    private String rejectReason;

    /** 是否推荐（0/1）。 */
    private Boolean featured;

    /** 推荐位排序。 */
    private Integer featuredOrder;

    /** 提交时间。 */
    private LocalDateTime submittedAt;

    /** 更新时间。 */
    private LocalDateTime updatedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getAgentId() {
        return agentId;
    }

    public void setAgentId(Long agentId) {
        this.agentId = agentId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getCommunity() {
        return community;
    }

    public void setCommunity(String community) {
        this.community = community;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getDistrict() {
        return district;
    }

    public void setDistrict(String district) {
        this.district = district;
    }

    public BigDecimal getLng() {
        return lng;
    }

    public void setLng(BigDecimal lng) {
        this.lng = lng;
    }

    public BigDecimal getLat() {
        return lat;
    }

    public void setLat(BigDecimal lat) {
        this.lat = lat;
    }

    public String getLayout() {
        return layout;
    }

    public void setLayout(String layout) {
        this.layout = layout;
    }

    public String getRentType() {
        return rentType;
    }

    public void setRentType(String rentType) {
        this.rentType = rentType;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getImages() {
        return images;
    }

    public void setImages(String images) {
        this.images = images;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getRejectReason() {
        return rejectReason;
    }

    public void setRejectReason(String rejectReason) {
        this.rejectReason = rejectReason;
    }

    public Boolean getFeatured() {
        return featured;
    }

    public void setFeatured(Boolean featured) {
        this.featured = featured;
    }

    public Integer getFeaturedOrder() {
        return featuredOrder;
    }

    public void setFeaturedOrder(Integer featuredOrder) {
        this.featuredOrder = featuredOrder;
    }

    public LocalDateTime getSubmittedAt() {
        return submittedAt;
    }

    public void setSubmittedAt(LocalDateTime submittedAt) {
        this.submittedAt = submittedAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
