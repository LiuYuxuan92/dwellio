package com.rental.platform.listing;

/**
 * 承租人房源检索可选排序字段（需求 2.3）。
 *
 * <p>承租人可按以下单一字段排序，方向由 {@link com.rental.platform.common.pagination.SortDirection}
 * 指定（未指定默认降序）：</p>
 * <ul>
 *   <li>{@link #PRICE}：按月租价格。</li>
 *   <li>{@link #DISTANCE}：按与参考坐标点的距离（需提供参考经纬度，否则该键为空排末尾）。</li>
 *   <li>{@link #UPDATE_TIME}：按更新时间（默认排序字段）。</li>
 * </ul>
 *
 * <p>排序由 {@link com.rental.platform.common.pagination.SortSupport} 在内存中完成，保证
 * 集合守恒与有序（Property 6，任务 1.7）。</p>
 */
public enum ListingSortField {

    /** 按月租价格排序。 */
    PRICE,

    /** 按与参考坐标点的距离排序。 */
    DISTANCE,

    /** 按更新时间排序（默认）。 */
    UPDATE_TIME;

    /**
     * 由字符串解析排序字段，未指定或无法识别时默认 {@link #UPDATE_TIME}。
     *
     * <p>识别规则（大小写不敏感、忽略首尾空白）：{@code "price"} → {@link #PRICE}；
     * {@code "distance"} → {@link #DISTANCE}；其余（含 {@code "updateTime"}/{@code null}）→ {@link #UPDATE_TIME}。</p>
     *
     * @param raw 外部输入的排序字段字符串，允许为 {@code null}
     * @return 解析后的排序字段，缺省为 {@link #UPDATE_TIME}
     */
    public static ListingSortField fromNullable(String raw) {
        if (raw == null) {
            return UPDATE_TIME;
        }
        String normalized = raw.trim();
        if ("price".equalsIgnoreCase(normalized)) {
            return PRICE;
        }
        if ("distance".equalsIgnoreCase(normalized)) {
            return DISTANCE;
        }
        return UPDATE_TIME;
    }
}
