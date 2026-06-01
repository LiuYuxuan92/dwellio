package com.rental.platform.revenue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;

import com.rental.platform.common.exception.ValidationException;
import com.rental.platform.revenue.entity.RevenueCategory;
import com.rental.platform.revenue.entity.RevenueItem;
import com.rental.platform.revenue.mapper.RevenueCategoryMapper;
import com.rental.platform.revenue.mapper.RevenueItemMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link RevenueService} 行为单元测试（任务 14.1，需求 23）。
 */
class RevenueServiceTest {

    private RevenueItemMapper itemMapper;
    private RevenueCategoryMapper categoryMapper;
    private RevenueService service;

    @BeforeEach
    void setUp() {
        itemMapper = mock(RevenueItemMapper.class);
        categoryMapper = mock(RevenueCategoryMapper.class);
        service = new RevenueService(itemMapper, categoryMapper);
    }

    @Test
    void recordRentalIncome_validRate_computesAmount() {
        RevenueItem item = service.recordRentalIncome(50L, new BigDecimal("10000.00"), new BigDecimal("0.1"));
        assertEquals(RevenueItem.CATEGORY_RENTAL, item.getCategory());
        assertEquals(0, item.getAmount().compareTo(new BigDecimal("1000.00")));
        verify(itemMapper).insert(any(RevenueItem.class));
    }

    @Test
    void recordRentalIncome_missingDealAmount_rejected() {
        assertThrows(ValidationException.class,
                () -> service.recordRentalIncome(50L, null, new BigDecimal("0.1")));
        verify(itemMapper, never()).insert(any(RevenueItem.class));
    }

    @Test
    void recordRentalIncome_invalidRate_rejected() {
        assertThrows(ValidationException.class,
                () -> service.recordRentalIncome(50L, new BigDecimal("10000.00"), new BigDecimal("1.5")));
        verify(itemMapper, never()).insert(any(RevenueItem.class));
    }

    @Test
    void recordStorefrontIncome_missingStore_rejected() {
        assertThrows(ValidationException.class,
                () -> service.recordStorefrontIncome(null, new BigDecimal("500.00")));
        verify(itemMapper, never()).insert(any(RevenueItem.class));
    }

    @Test
    void recordStorefrontIncome_valid_recordsWithStore() {
        RevenueItem item = service.recordStorefrontIncome(9L, new BigDecimal("500.00"));
        assertEquals(RevenueItem.CATEGORY_STOREFRONT, item.getCategory());
        assertEquals(9L, item.getStoreId());
    }

    @Test
    void recordResaleCommission_valid_records() {
        RevenueItem item = service.recordResaleCommission(7L, new BigDecimal("300.00"));
        assertEquals(RevenueItem.CATEGORY_RESALE_COMMISSION, item.getCategory());
    }

    @Test
    void addCategory_new_inserts() {
        when(categoryMapper.selectOne(any())).thenReturn(null);
        RevenueCategory c = service.addCategory("广告收入");
        assertEquals("广告收入", c.getName());
        verify(categoryMapper).insert(any(RevenueCategory.class));
    }

    @Test
    void addCategory_existing_returnsExisting() {
        RevenueCategory existing = new RevenueCategory();
        existing.setId(1L);
        existing.setName("广告收入");
        when(categoryMapper.selectOne(any())).thenReturn(existing);
        RevenueCategory c = service.addCategory("广告收入");
        assertEquals(1L, c.getId());
        verify(categoryMapper, never()).insert(any(RevenueCategory.class));
    }

    @Test
    void addCategory_blank_rejected() {
        assertThrows(ValidationException.class, () -> service.addCategory("  "));
    }
}
