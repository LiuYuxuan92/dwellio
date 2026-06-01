package com.rental.platform.listing;

import com.rental.platform.common.exception.ValidationException;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * 承租人房源检索条件（不可变纯值对象）。
 *
 * <p>承载多条件检索的过滤维度（需求 2.1）：</p>
 * <ul>
 *   <li>{@code district}（区域）</li>
 *   <li>{@code minPrice} / {@code maxPrice}（价格区间，闭区间 [min, max]）</li>
 *   <li>{@code layout}（户型）</li>
 *   <li>{@code rentType}（租赁类型）</li>
 * </ul>
 *
 * <p><b>未填写的条件视为不限</b>：字符串条件为 {@code null} 或空白即视为未填写，价格上/下限
 * 为 {@code null} 即视为该侧不限（需求 2.1）。</p>
 *
 * <h2>价格区间校验（需求 2.9，Property 7）</h2>
 * <p>{@link #isPriceRangeValid()} 与 {@link #validatePriceRange()} 提供<b>纯粹、可测试</b>的价格区间校验：
 * 当价格下限大于上限，或任一价格为负值时判定为非法。该校验不依赖数据库，可被属性测试直接驱动
 * （任务 6.3）。</p>
 *
 * <p>注：本类只负责过滤维度与价格区间校验；排序字段/方向与分页由请求层与服务层单独处理，
 * 以保持过滤谓词（{@link ListingSearchPredicate}）的纯粹性与可测试性。</p>
 */
public final class ListingSearchCriteria {

    /** 区域（未填写视为不限）。 */
    private final String district;

    /** 价格下限（含），{@code null} 表示下限不限。 */
    private final BigDecimal minPrice;

    /** 价格上限（含），{@code null} 表示上限不限。 */
    private final BigDecimal maxPrice;

    /** 户型（未填写视为不限）。 */
    private final String layout;

    /** 租赁类型（未填写视为不限）。 */
    private final String rentType;

    /**
     * 构造检索条件。任一参数均可为 {@code null}（视为该维度不限）。
     *
     * @param district 区域
     * @param minPrice 价格下限（含）
     * @param maxPrice 价格上限（含）
     * @param layout   户型
     * @param rentType 租赁类型
     */
    public ListingSearchCriteria(String district, BigDecimal minPrice, BigDecimal maxPrice,
                                 String layout, String rentType) {
        this.district = normalize(district);
        this.minPrice = minPrice;
        this.maxPrice = maxPrice;
        this.layout = normalize(layout);
        this.rentType = normalize(rentType);
    }

    /** 将空白字符串归一化为 {@code null}，以统一"未填写视为不限"的判定。 */
    private static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    // ---------------------------------------------------------------------
    // 价格区间校验（需求 2.9，Property 7）
    // ---------------------------------------------------------------------

    /**
     * 判断价格区间是否合法（纯函数）。
     *
     * <p>非法条件（满足任一即非法，需求 2.9）：</p>
     * <ul>
     *   <li>价格下限为负值；</li>
     *   <li>价格上限为负值；</li>
     *   <li>同时提供下限与上限且下限大于上限（{@code minPrice > maxPrice}）。</li>
     * </ul>
     *
     * <p>仅提供单侧价格、两侧均为 {@code null}、或 {@code min == max} 均视为合法。</p>
     *
     * @return 价格区间合法返回 {@code true}
     */
    public boolean isPriceRangeValid() {
        if (minPrice != null && minPrice.signum() < 0) {
            return false;
        }
        if (maxPrice != null && maxPrice.signum() < 0) {
            return false;
        }
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            return false;
        }
        return true;
    }

    /**
     * 强校验价格区间：非法时抛出 {@link ValidationException}（HTTP 400），且不返回房源列表（需求 2.9）。
     *
     * @throws ValidationException 当价格区间非法（下限大于上限或含负值）
     */
    public void validatePriceRange() {
        if (!isPriceRangeValid()) {
            throw new ValidationException(String.format(
                    "价格区间无效：下限不得大于上限且不得为负值（min=%s, max=%s）",
                    minPrice == null ? "不限" : minPrice.toPlainString(),
                    maxPrice == null ? "不限" : maxPrice.toPlainString()));
        }
    }

    // ---------------------------------------------------------------------
    // 访问器
    // ---------------------------------------------------------------------

    /** @return 区域（未填写时为 {@code null}）。 */
    public String getDistrict() {
        return district;
    }

    /** @return 价格下限（含），{@code null} 表示不限。 */
    public BigDecimal getMinPrice() {
        return minPrice;
    }

    /** @return 价格上限（含），{@code null} 表示不限。 */
    public BigDecimal getMaxPrice() {
        return maxPrice;
    }

    /** @return 户型（未填写时为 {@code null}）。 */
    public String getLayout() {
        return layout;
    }

    /** @return 租赁类型（未填写时为 {@code null}）。 */
    public String getRentType() {
        return rentType;
    }

    /** @return 是否提供了区域条件。 */
    public boolean hasDistrict() {
        return district != null;
    }

    /** @return 是否提供了户型条件。 */
    public boolean hasLayout() {
        return layout != null;
    }

    /** @return 是否提供了租赁类型条件。 */
    public boolean hasRentType() {
        return rentType != null;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ListingSearchCriteria that)) {
            return false;
        }
        return Objects.equals(district, that.district)
                && Objects.equals(minPrice, that.minPrice)
                && Objects.equals(maxPrice, that.maxPrice)
                && Objects.equals(layout, that.layout)
                && Objects.equals(rentType, that.rentType);
    }

    @Override
    public int hashCode() {
        return Objects.hash(district, minPrice, maxPrice, layout, rentType);
    }

    @Override
    public String toString() {
        return "ListingSearchCriteria{district=" + district
                + ", minPrice=" + minPrice
                + ", maxPrice=" + maxPrice
                + ", layout=" + layout
                + ", rentType=" + rentType + '}';
    }
}
