package com.rental.platform.listing;

import com.rental.platform.common.exception.ValidationException;

import java.math.BigDecimal;

/**
 * 地图找房视野范围（边界框 / bounding box，纯值对象）。
 *
 * <p>对应需求 2.6：地图找房返回"当前地图视野范围内"状态为在租的房源坐标点。视野由经纬度边界框
 * 表示：经度区间 {@code [minLng, maxLng]} 与纬度区间 {@code [minLat, maxLat]}。</p>
 *
 * <p>校验规则：四个边界均不可为 {@code null}，且每个区间下界不得大于上界；非法即抛出
 * {@link ValidationException}（HTTP 400）。本类为不可变值对象。</p>
 */
public final class MapViewport {

    /** 经度下界（含）。 */
    private final BigDecimal minLng;

    /** 经度上界（含）。 */
    private final BigDecimal maxLng;

    /** 纬度下界（含）。 */
    private final BigDecimal minLat;

    /** 纬度上界（含）。 */
    private final BigDecimal maxLat;

    /**
     * 构造视野边界框。
     *
     * @param minLng 经度下界（含）
     * @param maxLng 经度上界（含）
     * @param minLat 纬度下界（含）
     * @param maxLat 纬度上界（含）
     */
    public MapViewport(BigDecimal minLng, BigDecimal maxLng, BigDecimal minLat, BigDecimal maxLat) {
        this.minLng = minLng;
        this.maxLng = maxLng;
        this.minLat = minLat;
        this.maxLat = maxLat;
    }

    /**
     * 校验视野边界框合法性：四界非空且各区间下界不大于上界。
     *
     * @throws ValidationException 当任一边界为空或区间下界大于上界
     */
    public void validate() {
        if (minLng == null || maxLng == null || minLat == null || maxLat == null) {
            throw new ValidationException("地图视野范围参数不完整：需提供经纬度边界 minLng/maxLng/minLat/maxLat");
        }
        if (minLng.compareTo(maxLng) > 0) {
            throw new ValidationException("地图视野范围无效：经度下界不得大于上界");
        }
        if (minLat.compareTo(maxLat) > 0) {
            throw new ValidationException("地图视野范围无效：纬度下界不得大于上界");
        }
    }

    /** @return 经度下界（含）。 */
    public BigDecimal getMinLng() {
        return minLng;
    }

    /** @return 经度上界（含）。 */
    public BigDecimal getMaxLng() {
        return maxLng;
    }

    /** @return 纬度下界（含）。 */
    public BigDecimal getMinLat() {
        return minLat;
    }

    /** @return 纬度上界（含）。 */
    public BigDecimal getMaxLat() {
        return maxLat;
    }
}
