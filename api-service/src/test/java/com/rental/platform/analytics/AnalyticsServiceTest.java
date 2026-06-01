package com.rental.platform.analytics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import com.rental.platform.common.exception.BusinessException;
import com.rental.platform.common.exception.ValidationException;
import com.rental.platform.commission.mapper.CommissionMapper;
import com.rental.platform.listing.mapper.ListingMapper;
import com.rental.platform.order.entity.RentalOrder;
import com.rental.platform.order.mapper.RentalOrderMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link AnalyticsService} 行为单元测试（任务 16.1/16.3，需求 15）。
 */
class AnalyticsServiceTest {

    private RentalOrderMapper orderMapper;
    private CommissionMapper commissionMapper;
    private ListingMapper listingMapper;
    private AnalyticsService service;

    @BeforeEach
    void setUp() {
        orderMapper = mock(RentalOrderMapper.class);
        commissionMapper = mock(CommissionMapper.class);
        listingMapper = mock(ListingMapper.class);
        service = new AnalyticsService(orderMapper, commissionMapper, listingMapper);
    }

    @Test
    void byTime_nullRange_rejected() {
        assertThrows(ValidationException.class,
                () -> service.byTime(null, LocalDate.of(2025, 1, 1), TimeGranularity.DAY));
    }

    @Test
    void byTime_startAfterEnd_rejected() {
        assertThrows(ValidationException.class,
                () -> service.byTime(LocalDate.of(2025, 6, 1), LocalDate.of(2025, 1, 1), TimeGranularity.DAY));
    }

    @Test
    void byTime_spanOver366Days_rejected() {
        assertThrows(ValidationException.class,
                () -> service.byTime(LocalDate.of(2024, 1, 1), LocalDate.of(2025, 1, 5), TimeGranularity.DAY));
    }

    @Test
    void byTime_emptyRange_returnsEmptyWithZeroTotals() {
        when(orderMapper.selectList(any())).thenReturn(new ArrayList<>());
        StatResult result = service.byTime(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 1, 31), TimeGranularity.DAY);
        assertTrue(result.rows().isEmpty());
        assertEquals(0L, result.totalDealCount());
        assertEquals(0, result.totalDealAmount().compareTo(BigDecimal.ZERO));
    }

    @Test
    void export_overLimit_rejected() {
        // 构造超过上限的结果行
        List<StatRow> rows = new ArrayList<>() {
            @Override
            public int size() {
                return AnalyticsService.EXPORT_MAX_ROWS + 1; // 伪装超限，无需真实分配
            }
        };
        StatResult oversized = new StatResult(rows, 0, BigDecimal.ZERO, BigDecimal.ZERO);
        assertThrows(BusinessException.class, () -> service.export(oversized));
    }

    @Test
    void export_withinLimit_returnsSameRows() {
        StatRow row = new StatRow("2025-01-01", 1, new BigDecimal("100.00"), new BigDecimal("10.00"), 1);
        StatResult result = new StatResult(List.of(row), 1, new BigDecimal("100.00"), new BigDecimal("10.00"));
        assertEquals(result.rows(), service.export(result));
    }
}
