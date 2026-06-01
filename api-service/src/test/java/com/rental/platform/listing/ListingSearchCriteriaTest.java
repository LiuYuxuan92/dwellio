package com.rental.platform.listing;

import com.rental.platform.common.exception.ValidationException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ListingSearchCriteria} 价格区间校验与条件归一化单元测试（任务 6.1）。
 *
 * <p>验证需求 2.9 价格区间校验语义。全量输入空间的不变量由属性测试任务 6.3（Property 7）覆盖。</p>
 */
class ListingSearchCriteriaTest {

    private ListingSearchCriteria priceCriteria(String min, String max) {
        return new ListingSearchCriteria(null,
                min == null ? null : new BigDecimal(min),
                max == null ? null : new BigDecimal(max),
                null, null);
    }

    @Test
    void blankStringConditionsNormalizedToNull() {
        ListingSearchCriteria c = new ListingSearchCriteria("  ", null, null, "", "\t");
        assertNull(c.getDistrict());
        assertNull(c.getLayout());
        assertNull(c.getRentType());
        assertFalse(c.hasDistrict());
        assertFalse(c.hasLayout());
        assertFalse(c.hasRentType());
    }

    @Test
    void validRanges_accepted() {
        assertTrue(priceCriteria("3000", "6000").isPriceRangeValid());
        assertTrue(priceCriteria("5000", "5000").isPriceRangeValid()); // min == max
        assertTrue(priceCriteria("3000", null).isPriceRangeValid());   // 仅下限
        assertTrue(priceCriteria(null, "6000").isPriceRangeValid());   // 仅上限
        assertTrue(priceCriteria(null, null).isPriceRangeValid());     // 两侧不限
        assertTrue(priceCriteria("0", "0").isPriceRangeValid());       // 零值非负，合法
    }

    @Test
    void minGreaterThanMax_rejected() {
        assertFalse(priceCriteria("6000", "3000").isPriceRangeValid());
        assertThrows(ValidationException.class, () -> priceCriteria("6000", "3000").validatePriceRange());
    }

    @Test
    void negativeValues_rejected() {
        assertFalse(priceCriteria("-1", "6000").isPriceRangeValid());
        assertFalse(priceCriteria("3000", "-1").isPriceRangeValid());
        assertFalse(priceCriteria("-5", null).isPriceRangeValid());
        assertThrows(ValidationException.class, () -> priceCriteria("-1", null).validatePriceRange());
    }

    @Test
    void validRange_validateDoesNotThrow() {
        assertDoesNotThrow(() -> priceCriteria("3000", "6000").validatePriceRange());
        assertDoesNotThrow(() -> priceCriteria(null, null).validatePriceRange());
    }
}
