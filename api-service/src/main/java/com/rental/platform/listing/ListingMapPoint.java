package com.rental.platform.listing;

import com.rental.platform.listing.entity.Listing;

import java.math.BigDecimal;

/**
 * 地图找房坐标点（轻量视图）。
 *
 * <p>地图找房（需求 2.6）只需返回房源在地图上的定位与少量摘要信息，而非完整详情，因此以本轻量
 * DTO 承载坐标点，降低单次返回（≤500 点）的载荷。</p>
 *
 * @param id        房源 ID
 * @param lng       经度
 * @param lat       纬度
 * @param title     标题（用于地图气泡摘要）
 * @param price     月租价格（用于地图气泡摘要）
 */
public record ListingMapPoint(Long id, BigDecimal lng, BigDecimal lat, String title, BigDecimal price) {

    /**
     * 由房源实体构造坐标点视图。
     *
     * @param listing 房源实体，不可为 {@code null}
     * @return 坐标点视图
     */
    public static ListingMapPoint from(Listing listing) {
        return new ListingMapPoint(
                listing.getId(), listing.getLng(), listing.getLat(),
                listing.getTitle(), listing.getPrice());
    }
}
