package com.rental.platform.listing;

import com.rental.platform.listing.entity.Listing;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ListingSearchPredicate} 纯谓词单元测试（任务 6.1）。
 *
 * <p>验证承租人检索的核心过滤语义（需求 2.1）：仅在租房源可见、未填条件视为不限、已填条件须全部满足、
 * 价格区间为闭区间。全量输入空间的不变量由属性测试任务 6.2（Property 4）覆盖。</p>
 */
class ListingSearchPredicateTest {

    private Listing onRent(String district, String layout, String rentType, String price) {
        Listing l = new Listing();
        l.setStatus(ListingStatus.ON_RENT);
        l.setDistrict(district);
        l.setLayout(layout);
        l.setRentType(rentType);
        l.setPrice(price == null ? null : new BigDecimal(price));
        return l;
    }

    private ListingSearchCriteria criteria(String district, String min, String max, String layout, String rentType) {
        return new ListingSearchCriteria(district,
                min == null ? null : new BigDecimal(min),
                max == null ? null : new BigDecimal(max),
                layout, rentType);
    }

    @Test
    void nullListing_doesNotMatch() {
        assertFalse(ListingSearchPredicate.matches(null, null));
    }

    @Test
    void nonOnRentListing_neverMatches_evenWithNoCriteria() {
        Listing l = onRent("朝阳", "二室一厅", "整租", "5000.00");
        l.setStatus(ListingStatus.PENDING_AUDIT);
        assertFalse(ListingSearchPredicate.matches(l, null));
        l.setStatus(ListingStatus.OFFLINE);
        assertFalse(ListingSearchPredicate.matches(l, null));
        l.setStatus(ListingStatus.REJECTED);
        assertFalse(ListingSearchPredicate.matches(l, null));
    }

    @Test
    void onRentWithNoCriteria_matches() {
        assertTrue(ListingSearchPredicate.matches(onRent("朝阳", "二室一厅", "整租", "5000.00"), null));
    }

    @Test
    void allFilledConditionsMustMatch() {
        Listing l = onRent("朝阳", "二室一厅", "整租", "5000.00");
        // 全部命中
        assertTrue(ListingSearchPredicate.matches(l, criteria("朝阳", "3000", "6000", "二室一厅", "整租")));
        // 区域不符
        assertFalse(ListingSearchPredicate.matches(l, criteria("海淀", null, null, null, null)));
        // 户型不符
        assertFalse(ListingSearchPredicate.matches(l, criteria(null, null, null, "三室一厅", null)));
        // 租赁类型不符
        assertFalse(ListingSearchPredicate.matches(l, criteria(null, null, null, null, "合租")));
    }

    @Test
    void unfilledConditionsAreUnconstrained() {
        Listing l = onRent("朝阳", "二室一厅", "整租", "5000.00");
        // 仅约束区域，其余不限
        assertTrue(ListingSearchPredicate.matches(l, criteria("朝阳", null, null, null, null)));
        // 空白条件归一化为不限
        assertTrue(ListingSearchPredicate.matches(l, criteria("  ", null, null, "", null)));
    }

    @Test
    void priceRange_closedInterval() {
        Listing l = onRent("朝阳", "二室一厅", "整租", "5000.00");
        // 边界值（闭区间）命中
        assertTrue(ListingSearchPredicate.matches(l, criteria(null, "5000", "5000", null, null)));
        // 低于下限
        assertFalse(ListingSearchPredicate.matches(l, criteria(null, "5001", null, null, null)));
        // 高于上限
        assertFalse(ListingSearchPredicate.matches(l, criteria(null, null, "4999", null, null)));
        // 仅单侧下限
        assertTrue(ListingSearchPredicate.matches(l, criteria(null, "3000", null, null, null)));
    }

    @Test
    void priceCondition_butListingPriceNull_doesNotMatch() {
        Listing l = onRent("朝阳", "二室一厅", "整租", null);
        assertFalse(ListingSearchPredicate.matches(l, criteria(null, "3000", "6000", null, null)));
        // 无价格条件时，价格为 null 仍可匹配
        assertTrue(ListingSearchPredicate.matches(l, criteria("朝阳", null, null, null, null)));
    }
}
