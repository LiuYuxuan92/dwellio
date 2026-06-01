package com.rental.platform.listing;

import com.rental.platform.common.pagination.SortDirection;

import java.math.BigDecimal;

/**
 * 承租人房源检索请求（过滤条件 + 排序 + 分页 + 距离排序参考点）。
 *
 * <p>聚合一次检索所需的全部入参（需求 2.1/2.2/2.3）：</p>
 * <ul>
 *   <li>{@code criteria}：多条件过滤（区域/价格区间/户型/租赁类型，未填视为不限）。</li>
 *   <li>{@code sortField} / {@code sortDirection}：单字段排序与方向（未指定方向默认降序）。</li>
 *   <li>{@code page} / {@code size}：分页参数（默认 20，范围 1–100，由 {@code PageRequest} 裁剪）。</li>
 *   <li>{@code refLng} / {@code refLat}：按距离排序时的参考坐标点（可选）。</li>
 * </ul>
 *
 * <p>本类为不可变值对象。价格区间校验委托给 {@link ListingSearchCriteria#validatePriceRange()}。</p>
 */
public final class ListingSearchRequest {

    private final ListingSearchCriteria criteria;
    private final ListingSortField sortField;
    private final SortDirection sortDirection;
    private final Integer page;
    private final Integer size;
    private final BigDecimal refLng;
    private final BigDecimal refLat;

    /**
     * 全参构造。
     *
     * @param criteria      过滤条件（{@code null} 视为无过滤，仅返回在租）
     * @param sortField     排序字段（{@code null} 默认更新时间）
     * @param sortDirection 排序方向（{@code null} 默认降序）
     * @param page          页号（{@code null} 默认 1）
     * @param size          每页条数（{@code null} 默认 20）
     * @param refLng        距离排序参考点经度（可选）
     * @param refLat        距离排序参考点纬度（可选）
     */
    public ListingSearchRequest(ListingSearchCriteria criteria,
                                ListingSortField sortField,
                                SortDirection sortDirection,
                                Integer page,
                                Integer size,
                                BigDecimal refLng,
                                BigDecimal refLat) {
        this.criteria = criteria == null
                ? new ListingSearchCriteria(null, null, null, null, null)
                : criteria;
        this.sortField = sortField == null ? ListingSortField.UPDATE_TIME : sortField;
        this.sortDirection = sortDirection == null ? SortDirection.DESC : sortDirection;
        this.page = page;
        this.size = size;
        this.refLng = refLng;
        this.refLat = refLat;
    }

    /** @return 过滤条件（永不为 {@code null}）。 */
    public ListingSearchCriteria getCriteria() {
        return criteria;
    }

    /** @return 排序字段（永不为 {@code null}）。 */
    public ListingSortField getSortField() {
        return sortField;
    }

    /** @return 排序方向（永不为 {@code null}）。 */
    public SortDirection getSortDirection() {
        return sortDirection;
    }

    /** @return 页号（可能为 {@code null}，由分页组件回退默认值）。 */
    public Integer getPage() {
        return page;
    }

    /** @return 每页条数（可能为 {@code null}，由分页组件回退默认值）。 */
    public Integer getSize() {
        return size;
    }

    /** @return 距离排序参考点经度（可能为 {@code null}）。 */
    public BigDecimal getRefLng() {
        return refLng;
    }

    /** @return 距离排序参考点纬度（可能为 {@code null}）。 */
    public BigDecimal getRefLat() {
        return refLat;
    }
}
