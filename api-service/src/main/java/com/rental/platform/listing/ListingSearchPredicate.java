package com.rental.platform.listing;

import com.rental.platform.listing.entity.Listing;

import java.math.BigDecimal;

/**
 * 房源检索过滤谓词（纯函数）。
 *
 * <p>本类不依赖数据库、缓存或 Spring 容器，仅基于一个 {@link Listing} 与一组
 * {@link ListingSearchCriteria} 判定该房源是否应出现在承租人的检索结果中。将过滤语义与数据访问
 * 彻底解耦，使其可被属性测试（Property 4：检索结果满足全部已填条件且仅含在租房源，任务 6.2）
 * 以纯函数方式直接驱动，无需真实 DB。</p>
 *
 * <h2>匹配语义（需求 2.1）</h2>
 * <p>一个房源 <b>匹配</b> 当且仅当同时满足：</p>
 * <ol>
 *   <li>状态为"在租"（{@link ListingStatus#ON_RENT}）——承租人仅可见在租房源；</li>
 *   <li>满足<b>全部已填写</b>的条件（未填写的条件视为不限，不施加约束）：
 *     <ul>
 *       <li>区域：房源 {@code district} 等于条件区域；</li>
 *       <li>价格下限：房源 {@code price} ≥ {@code minPrice}；</li>
 *       <li>价格上限：房源 {@code price} ≤ {@code maxPrice}；</li>
 *       <li>户型：房源 {@code layout} 等于条件户型；</li>
 *       <li>租赁类型：房源 {@code rentType} 等于条件租赁类型。</li>
 *     </ul>
 *   </li>
 * </ol>
 *
 * <p>该谓词与服务层 DB 查询（{@code ListingQueryService}）保持<b>语义一致</b>：服务层用等价的
 * 条件构造器生成参数化查询，本谓词用于内存判定与属性测试断言，二者对同一 (房源, 条件) 给出相同结果。</p>
 *
 * <p>设计为无状态静态方法，禁止实例化。</p>
 */
public final class ListingSearchPredicate {

    private ListingSearchPredicate() {
        throw new AssertionError("工具类禁止实例化");
    }

    /**
     * 判定房源是否匹配检索条件且为"在租"。
     *
     * @param listing  待判定房源，{@code null} 视为不匹配
     * @param criteria 检索条件，{@code null} 视为无任何过滤条件（仅要求在租）
     * @return 当且仅当房源为在租且满足全部已填写条件时返回 {@code true}
     */
    public static boolean matches(Listing listing, ListingSearchCriteria criteria) {
        if (listing == null) {
            return false;
        }
        // 不变量 1：仅在租房源可见（需求 2.1）
        if (!ListingStatus.isOnRent(listing.getStatus())) {
            return false;
        }
        if (criteria == null) {
            return true;
        }
        // 不变量 2：满足全部已填写条件（未填写视为不限）
        if (criteria.hasDistrict() && !criteria.getDistrict().equals(listing.getDistrict())) {
            return false;
        }
        if (criteria.hasLayout() && !criteria.getLayout().equals(listing.getLayout())) {
            return false;
        }
        if (criteria.hasRentType() && !criteria.getRentType().equals(listing.getRentType())) {
            return false;
        }
        if (!matchesPriceRange(listing.getPrice(), criteria.getMinPrice(), criteria.getMaxPrice())) {
            return false;
        }
        return true;
    }

    /**
     * 判定价格是否落在已填写的价格区间内（闭区间，未填写侧不限）。
     *
     * <p>当存在价格条件（下限或上限任一非空）而房源价格为 {@code null} 时，视为不满足价格条件。</p>
     *
     * @param price    房源价格
     * @param minPrice 价格下限（含），{@code null} 表示下限不限
     * @param maxPrice 价格上限（含），{@code null} 表示上限不限
     * @return 价格满足区间约束返回 {@code true}
     */
    static boolean matchesPriceRange(BigDecimal price, BigDecimal minPrice, BigDecimal maxPrice) {
        boolean hasPriceCondition = minPrice != null || maxPrice != null;
        if (!hasPriceCondition) {
            return true;
        }
        if (price == null) {
            return false;
        }
        if (minPrice != null && price.compareTo(minPrice) < 0) {
            return false;
        }
        if (maxPrice != null && price.compareTo(maxPrice) > 0) {
            return false;
        }
        return true;
    }

    /**
     * 判定房源是否落入地图视野范围（边界框）且为"在租"（需求 2.6）。
     *
     * <p>本谓词与 {@link ListingQueryService#mapSearch(MapViewport)} 的数据库过滤条件
     * 保持<b>语义一致</b>：服务层以参数化 {@code status = ON_RENT} 与经纬度区间约束生成查询，
     * 本谓词以等价判定用于内存匹配与属性测试断言（Property 4 / 任务 6.2）。匹配条件：</p>
     * <ol>
     *   <li>状态为"在租"（仅暴露在租房源）；</li>
     *   <li>房源经度 {@code lng} 落在 {@code [minLng, maxLng]} 闭区间内；</li>
     *   <li>房源纬度 {@code lat} 落在 {@code [minLat, maxLat]} 闭区间内。</li>
     * </ol>
     *
     * <p>房源缺失经度或纬度，或视野任一边界为空时，视为不匹配（无法判定落点）。</p>
     *
     * @param listing  待判定房源，{@code null} 视为不匹配
     * @param viewport 地图视野边界框，{@code null} 视为不匹配
     * @return 当且仅当房源为在租且坐标落入视野范围内时返回 {@code true}
     */
    public static boolean matchesViewport(Listing listing, MapViewport viewport) {
        if (listing == null || viewport == null) {
            return false;
        }
        if (!ListingStatus.isOnRent(listing.getStatus())) {
            return false;
        }
        BigDecimal lng = listing.getLng();
        BigDecimal lat = listing.getLat();
        if (lng == null || lat == null) {
            return false;
        }
        if (viewport.getMinLng() == null || viewport.getMaxLng() == null
                || viewport.getMinLat() == null || viewport.getMaxLat() == null) {
            return false;
        }
        if (lng.compareTo(viewport.getMinLng()) < 0 || lng.compareTo(viewport.getMaxLng()) > 0) {
            return false;
        }
        if (lat.compareTo(viewport.getMinLat()) < 0 || lat.compareTo(viewport.getMaxLat()) > 0) {
            return false;
        }
        return true;
    }

    /**
     * 判定房源是否在小区名、地址或标题中包含关键字且为"在租"（需求 2.7）。
     *
     * <p>本谓词与 {@link ListingQueryService#searchByKeyword(String, Integer, Integer)} 的数据库
     * 过滤条件保持<b>语义一致</b>：服务层以参数化 {@code LIKE} 在 {@code community/address/title}
     * 三字段上做"或"匹配并限定在租，本谓词以等价的子串包含判定（大小写敏感）用于属性测试断言
     * （Property 4 / 任务 6.2）。匹配条件：</p>
     * <ol>
     *   <li>状态为"在租"（仅暴露在租房源）；</li>
     *   <li>关键字（去除首尾空白后非空）为小区名、地址或标题之一的子串。</li>
     * </ol>
     *
     * @param listing 待判定房源，{@code null} 视为不匹配
     * @param keyword 搜索关键字，{@code null} 或空白视为不匹配
     * @return 当且仅当房源为在租且关键字命中任一文本字段时返回 {@code true}
     */
    public static boolean matchesKeyword(Listing listing, String keyword) {
        if (listing == null || keyword == null) {
            return false;
        }
        if (!ListingStatus.isOnRent(listing.getStatus())) {
            return false;
        }
        String trimmed = keyword.trim();
        if (trimmed.isEmpty()) {
            return false;
        }
        return containsKeyword(listing.getCommunity(), trimmed)
                || containsKeyword(listing.getAddress(), trimmed)
                || containsKeyword(listing.getTitle(), trimmed);
    }

    /**
     * 判定文本字段是否包含关键字（{@code null} 字段视为不包含）。
     *
     * @param field   文本字段
     * @param keyword 关键字（已去除首尾空白且非空）
     * @return 字段非空且包含关键字返回 {@code true}
     */
    private static boolean containsKeyword(String field, String keyword) {
        return field != null && field.contains(keyword);
    }
}
