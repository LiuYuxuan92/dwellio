package com.rental.platform.commission;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;

import com.rental.platform.common.exception.BusinessException;
import com.rental.platform.common.exception.ResourceNotFoundException;
import com.rental.platform.common.exception.ValidationException;
import com.rental.platform.commission.entity.Commission;
import com.rental.platform.commission.entity.SettlementSheet;
import com.rental.platform.commission.mapper.CommissionMapper;
import com.rental.platform.commission.mapper.SettlementSheetMapper;
import com.rental.platform.ledger.LedgerService;
import com.rental.platform.ledger.entity.LedgerEntry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link CommissionService} 行为单元测试（任务 12.1/12.3/12.5，需求 8/16/22）。
 */
class CommissionServiceTest {

    private CommissionMapper commissionMapper;
    private SettlementSheetMapper sheetMapper;
    private LedgerService ledger;
    private CommissionService service;

    @BeforeEach
    void setUp() {
        commissionMapper = mock(CommissionMapper.class);
        sheetMapper = mock(SettlementSheetMapper.class);
        ledger = mock(LedgerService.class);
        service = new CommissionService(commissionMapper, sheetMapper, ledger);
    }

    // ---- 计算（需求 8.4/8.5/22.1） ----

    @Test
    void calculate_validInput_createsPendingSettle() {
        when(commissionMapper.selectOne(any())).thenReturn(null);
        Commission c = service.calculateOnOrderCompleted(50L, 7L,
                new BigDecimal("10000.00"), new BigDecimal("0.1000"));
        assertEquals(CommissionStatus.PENDING_SETTLE, c.getStatus());
        assertEquals(0, c.getAmount().compareTo(new BigDecimal("1000.00")));
        verify(commissionMapper).insert(any(Commission.class));
    }

    @Test
    void calculate_missingBaseAmount_rejected() {
        assertThrows(ValidationException.class,
                () -> service.calculateOnOrderCompleted(50L, 7L, null, new BigDecimal("0.1")));
        verify(commissionMapper, never()).insert(any(Commission.class));
    }

    @Test
    void calculate_invalidRate_rejected() {
        assertThrows(ValidationException.class,
                () -> service.calculateOnOrderCompleted(50L, 7L, new BigDecimal("10000.00"), new BigDecimal("1.5")));
        verify(commissionMapper, never()).insert(any(Commission.class));
    }

    @Test
    void calculate_existing_isIdempotent() {
        Commission existing = new Commission();
        existing.setId(1L);
        existing.setStatus(CommissionStatus.PENDING_SETTLE);
        when(commissionMapper.selectOne(any())).thenReturn(existing);
        Commission result = service.calculateOnOrderCompleted(50L, 7L,
                new BigDecimal("10000.00"), new BigDecimal("0.1"));
        assertEquals(1L, result.getId());
        verify(commissionMapper, never()).insert(any(Commission.class));
    }

    // ---- 冲销（需求 22.6） ----

    @Test
    void reverseByOrder_pendingSettle_movesToReversed() {
        Commission c = new Commission();
        c.setId(1L);
        c.setOrderId(50L);
        c.setStatus(CommissionStatus.PENDING_SETTLE);
        when(commissionMapper.selectOne(any())).thenReturn(c);
        service.reverseByOrder(50L);
        assertEquals(CommissionStatus.REVERSED, c.getStatus());
    }

    @Test
    void reverseByOrder_noCommission_noop() {
        when(commissionMapper.selectOne(any())).thenReturn(null);
        service.reverseByOrder(50L);
        verify(commissionMapper, never()).updateById(any(Commission.class));
    }

    // ---- 发放（需求 16.3/16.4） ----

    @Test
    void payout_success_settlesAll_recordsLedger() {
        SettlementSheet sheet = new SettlementSheet();
        sheet.setId(1L);
        sheet.setStatus(SettlementSheet.STATUS_PENDING_PAYOUT);
        sheet.setTotalAmount(new BigDecimal("200.00"));
        Commission c1 = pendingCommission(1L);
        Commission c2 = pendingCommission(2L);
        when(sheetMapper.selectById(1L)).thenReturn(sheet);
        when(commissionMapper.selectList(any())).thenReturn(List.of(c1, c2));
        when(ledger.record(anyString(), any(), any(), anyString())).thenReturn(new LedgerEntry());

        SettlementSheet result = service.payout(1L);
        assertEquals(SettlementSheet.STATUS_PAID_OUT, result.getStatus());
        assertEquals(CommissionStatus.SETTLED, c1.getStatus());
        assertEquals(CommissionStatus.SETTLED, c2.getStatus());
        verify(ledger).record(eq(CommissionService.LEDGER_SOURCE_COMMISSION), eq(1L),
                eq(new BigDecimal("200.00")), eq(LedgerEntry.DIRECTION_EXPENSE));
    }

    @Test
    void payout_nonPending_rejected() {
        SettlementSheet sheet = new SettlementSheet();
        sheet.setId(1L);
        sheet.setStatus(SettlementSheet.STATUS_PAID_OUT);
        when(sheetMapper.selectById(1L)).thenReturn(sheet);
        assertThrows(BusinessException.class, () -> service.payout(1L));
    }

    @Test
    void payout_nonExistent_throwsNotFound() {
        when(sheetMapper.selectById(404L)).thenReturn(null);
        assertThrows(ResourceNotFoundException.class, () -> service.payout(404L));
    }

    private Commission pendingCommission(long id) {
        Commission c = new Commission();
        c.setId(id);
        c.setSettlementId(1L);
        c.setStatus(CommissionStatus.PENDING_SETTLE);
        c.setAmount(new BigDecimal("100.00"));
        return c;
    }
}
