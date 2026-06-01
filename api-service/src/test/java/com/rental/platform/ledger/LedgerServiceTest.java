package com.rental.platform.ledger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.rental.platform.common.exception.BusinessException;
import com.rental.platform.common.exception.ResourceNotFoundException;
import com.rental.platform.common.exception.ValidationException;
import com.rental.platform.ledger.entity.LedgerEntry;
import com.rental.platform.ledger.mapper.LedgerEntryMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link LedgerService} 行为单元测试（任务 11.1/11.3/11.5，需求 14）。
 */
class LedgerServiceTest {

    private LedgerEntryMapper mapper;
    private LedgerService service;

    @BeforeEach
    void setUp() {
        mapper = mock(LedgerEntryMapper.class);
        service = new LedgerService(mapper);
    }

    private LedgerEntry normal(long id, String direction, String amount) {
        LedgerEntry e = new LedgerEntry();
        e.setId(id);
        e.setSourceType("PAYMENT");
        e.setSourceId(100L);
        e.setEntryKind(LedgerEntry.KIND_NORMAL);
        e.setDirection(direction);
        e.setAmount(new BigDecimal(amount));
        e.setReversed(false);
        return e;
    }

    // ---- 记账（需求 14.1/14.4） ----

    @Test
    void record_firstTime_inserts() {
        when(mapper.selectOne(any())).thenReturn(null);
        LedgerEntry result = service.record("PAYMENT", 100L, new BigDecimal("5000.00"),
                LedgerEntry.DIRECTION_INCOME);
        assertEquals(LedgerEntry.KIND_NORMAL, result.getEntryKind());
        verify(mapper).insert(any(LedgerEntry.class));
    }

    @Test
    void record_existing_isIdempotent_noInsert() {
        LedgerEntry existing = normal(1L, LedgerEntry.DIRECTION_INCOME, "5000.00");
        when(mapper.selectOne(any())).thenReturn(existing);
        LedgerEntry result = service.record("PAYMENT", 100L, new BigDecimal("5000.00"),
                LedgerEntry.DIRECTION_INCOME);
        assertSame(existing, result);
        verify(mapper, never()).insert(any(LedgerEntry.class));
    }

    @Test
    void record_invalidDirection_rejected() {
        assertThrows(ValidationException.class,
                () -> service.record("PAYMENT", 100L, new BigDecimal("5000.00"), "FOO"));
    }

    @Test
    void record_invalidAmount_rejected() {
        assertThrows(ValidationException.class,
                () -> service.record("PAYMENT", 100L, new BigDecimal("0.00"), LedgerEntry.DIRECTION_INCOME));
    }

    // ---- 冲正（需求 14.5/14.8） ----

    @Test
    void reverse_normalEntry_generatesOpposite_marksReversed() {
        LedgerEntry origin = normal(1L, LedgerEntry.DIRECTION_INCOME, "5000.00");
        when(mapper.selectById(1L)).thenReturn(origin);
        LedgerEntry reversal = service.reverse(1L);
        assertEquals(LedgerEntry.DIRECTION_EXPENSE, reversal.getDirection());
        assertEquals(1L, reversal.getReversalOf());
        org.junit.jupiter.api.Assertions.assertTrue(origin.getReversed());
        verify(mapper).insert(any(LedgerEntry.class));
        verify(mapper).updateById(origin);
    }

    @Test
    void reverse_alreadyReversed_rejected() {
        LedgerEntry origin = normal(1L, LedgerEntry.DIRECTION_INCOME, "5000.00");
        origin.setReversed(true);
        when(mapper.selectById(1L)).thenReturn(origin);
        assertThrows(BusinessException.class, () -> service.reverse(1L));
        verify(mapper, never()).insert(any(LedgerEntry.class));
    }

    @Test
    void reverse_reversalEntry_rejected() {
        LedgerEntry reversalEntry = normal(2L, LedgerEntry.DIRECTION_EXPENSE, "5000.00");
        reversalEntry.setEntryKind(LedgerEntry.KIND_REVERSAL);
        reversalEntry.setReversalOf(1L);
        when(mapper.selectById(2L)).thenReturn(reversalEntry);
        assertThrows(BusinessException.class, () -> service.reverse(2L));
        verify(mapper, never()).insert(any(LedgerEntry.class));
    }

    @Test
    void reverse_nonExistent_throwsNotFound() {
        when(mapper.selectById(404L)).thenReturn(null);
        assertThrows(ResourceNotFoundException.class, () -> service.reverse(404L));
    }

    // ---- 区间查询（需求 14.6/14.7） ----

    @Test
    void summarize_startAfterEnd_rejected() {
        LocalDateTime start = LocalDateTime.of(2025, 6, 1, 0, 0);
        LocalDateTime end = LocalDateTime.of(2025, 1, 1, 0, 0);
        assertThrows(ValidationException.class, () -> service.summarize(start, end));
    }
}
