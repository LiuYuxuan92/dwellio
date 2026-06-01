package com.rental.platform.listing.web;

import java.math.BigDecimal;

/**
 * {@code POST /listings/search} 请求体。
 *
 * <p>承载承租人多条件检索入参（需求 2.1/2.2/2.3）。所有字段可选，未填写的条件视为不限。
 * 价格区间校验在服务层 {@code ListingSearchCriteria.validatePriceRange()} 完成（需求 2.9）。</p>
 */
public class ListingSearchBody {

    /** 区域（未填写视为不限）。 */
    private String district;

    /** 价格下限（含），{@code null} 表示下限不限。 */
    private BigDecimal minPrice;

    /** 价格上限（含），{@code null} 表示上限不限。 */
    private BigDecimal maxPrice;

    /** 户型（未填写视为不限）。 */
    private String layout;

    /** 租赁类型（未填写视为不限）。 */
    private String rentType;

    /** 排序字段：price/distance/updateTime（默认 updateTime）。 */
    private String sortField;

    /** 排序方向：asc/desc（未指定默认 desc）。 */
    private String sortDirection;

    /** 页号（默认 1）。 */
    private Integer page;

    /** 每页条数（默认 20，范围 1–100）。 */
    private Integer size;

    /** 距离排序参考点经度（按距离排序时可选）。 */
    private BigDecimal refLng;

    /** 距离排序参考点纬度（按距离排序时可选）。 */
    private BigDecimal refLat;

    public String getDistrict() {
        return district;
    }

    public void setDistrict(String district) {
        this.district = district;
    }

    public BigDecimal getMinPrice() {
        return minPrice;
    }

    public void setMinPrice(BigDecimal minPrice) {
        this.minPrice = minPrice;
    }

    public BigDecimal getMaxPrice() {
        return maxPrice;
    }

    public void setMaxPrice(BigDecimal maxPrice) {
        this.maxPrice = maxPrice;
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

    public String getSortField() {
        return sortField;
    }

    public void setSortField(String sortField) {
        this.sortField = sortField;
    }

    public String getSortDirection() {
        return sortDirection;
    }

    public void setSortDirection(String sortDirection) {
        this.sortDirection = sortDirection;
    }

    public Integer getPage() {
        return page;
    }

    public void setPage(Integer page) {
        this.page = page;
    }

    public Integer getSize() {
        return size;
    }

    public void setSize(Integer size) {
        this.size = size;
    }

    public BigDecimal getRefLng() {
        return refLng;
    }

    public void setRefLng(BigDecimal refLng) {
        this.refLng = refLng;
    }

    public BigDecimal getRefLat() {
        return refLat;
    }

    public void setRefLat(BigDecimal refLat) {
        this.refLat = refLat;
    }
}
