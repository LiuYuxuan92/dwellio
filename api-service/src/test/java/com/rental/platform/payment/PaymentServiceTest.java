package com.rental.platform.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;

import com.rental.platform.common.exception.BusinessException;
import com.rental.platform.common.exception.ResourceNotFoundException;
import com.rental.platform.common.exception.ValidationException;
import com.rental.platform.payment.channel.PaymentChannelClient;
import com.rental.platform.payment.entity.PaymentTxn;
import com.rental.platform.payment.entity.RefundOrder;
import com.rental.platform.payment.mapper.PaymentTxnMapper;
import com.rental.platform.payment.mapper.RefundOrderMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link PaymentService} 行为单元测试（任务 10.1/10.4，需求 4/19）。
 */
class PaymentServiceTest {

    private PaymentTxnMapper txnMapper;
    private RefundOrderMapper refundMapper;
    private PaymentChannelClient channel;
    private PaymentNotifier notifier;
    private PaymentService service;

    @BeforeEach
    void setUp() {
        txnMapper = mock(PaymentTxnMapper.class);
        refundMapper = mock(RefundOrderMapper.class);
        channel = mock(PaymentChannelClient.class);
        notifier = mock(PaymentNotifier.class);
        service = new PaymentService(txnMapper, refundMapper, channel, notifier);
    }

    private PaymentTxn paidTxn(String platformNo, BigDecimal amount) {
        PaymentTxn t = new PaymentTxn();
        t.setId(1L);
        t.setPlatformNo(platformNo);
        t.setOrderId(100L);
        t.setAmount(amount);
        t.setStatus(PaymentTxn.STATUS_PAID);
        t.setCallbackProcessed(false);
        return t;
    }

    // ---- 预支付（需求 4.1） ----

    @Test
    void prepay_validAmount_createsTxn_andReturnsParams() {
        when(channel.createPrepay(anyString(), anyLong())).thenReturn("prepay_params");
        PaymentService.PrepayResult result = service.prepay(100L, new BigDecimal("5000.00"));
        assertEquals("prepay_params", result.prepayParams());
        verify(txnMapper).insert(any(PaymentTxn.class));
    }

    @Test
    void prepay_invalidAmount_rejected() {
        assertThrows(ValidationException.class, () -> service.prepay(100L, new BigDecimal("0.00")));
        verify(txnMapper, never()).insert(any(PaymentTxn.class));
    }

    // ---- 回调（需求 4.2/4.3/4.9/19.5） ----

    @Test
    void callback_invalidSignature_rejected_noStateChange() {
        when(channel.verifyCallbackSignature(anyString(), anyString())).thenReturn(false);
        assertThrows(BusinessException.class,
                () -> service.handleCallback("PAY1", "CH1", "payload", "bad"));
        verify(txnMapper, never()).updateById(any(PaymentTxn.class));
        verify(notifier, never()).notifyPaid(anyLong(), anyString());
    }

    @Test
    void callback_firstSuccess_marksPaid_andNotifiesOnce() {
        PaymentTxn pending = paidTxn("PAY1", new BigDecimal("5000.00"));
        pending.setStatus(PaymentTxn.STATUS_PENDING_PAY);
        when(channel.verifyCallbackSignature(anyString(), anyString())).thenReturn(true);
        when(txnMapper.selectOne(any())).thenReturn(pending);
        doAnswer(inv -> {
            PaymentTxn arg = inv.getArgument(0);
            pending.setStatus(arg.getStatus());
            pending.setCallbackProcessed(arg.getCallbackProcessed());
            pending.setChannelNo(arg.getChannelNo());
            return 1;
        }).when(txnMapper).updateById(any(PaymentTxn.class));

        PaymentService.CallbackResult result = service.handleCallback("PAY1", "CH1", "payload", "sig");
        assertTrue(result.firstTime());
        assertEquals(PaymentTxn.STATUS_PAID, pending.getStatus());
        assertEquals("CH1", pending.getChannelNo());
        verify(notifier, times(1)).notifyPaid(anyLong(), anyString());
    }

    @Test
    void callback_repeated_isIdempotent_noDoubleProcessOrNotify() {
        PaymentTxn processed = paidTxn("PAY1", new BigDecimal("5000.00"));
        processed.setCallbackProcessed(true);
        when(channel.verifyCallbackSignature(anyString(), anyString())).thenReturn(true);
        when(txnMapper.selectOne(any())).thenReturn(processed);

        PaymentService.CallbackResult result = service.handleCallback("PAY1", "CH1", "payload", "sig");
        assertFalse(result.firstTime());
        verify(txnMapper, never()).updateById(any(PaymentTxn.class));
        verify(notifier, never()).notifyPaid(anyLong(), anyString());
    }

    @Test
    void callback_txnNotFound_rejected() {
        when(channel.verifyCallbackSignature(anyString(), anyString())).thenReturn(true);
        when(txnMapper.selectOne(any())).thenReturn(null);
        assertThrows(ResourceNotFoundException.class,
                () -> service.handleCallback("PAY404", "CH1", "payload", "sig"));
    }

    // ---- 退款（需求 4.4/4.10/19.6） ----

    @Test
    void refund_paidAndNoExisting_createsRefunding() {
        when(txnMapper.selectOne(any())).thenReturn(paidTxn("PAY1", new BigDecimal("5000.00")));
        when(refundMapper.selectCount(any())).thenReturn(0L);
        RefundOrder refund = service.refund(100L, new BigDecimal("5000.00"));
        assertEquals(RefundOrder.STATUS_REFUNDING, refund.getStatus());
        verify(refundMapper).insert(any(RefundOrder.class));
    }

    @Test
    void refund_notPaid_rejected() {
        PaymentTxn pending = paidTxn("PAY1", new BigDecimal("5000.00"));
        pending.setStatus(PaymentTxn.STATUS_PENDING_PAY);
        when(txnMapper.selectOne(any())).thenReturn(pending);
        assertThrows(BusinessException.class, () -> service.refund(100L, new BigDecimal("5000.00")));
        verify(refundMapper, never()).insert(any(RefundOrder.class));
    }

    @Test
    void refund_existingRefund_rejected() {
        when(txnMapper.selectOne(any())).thenReturn(paidTxn("PAY1", new BigDecimal("5000.00")));
        when(refundMapper.selectCount(any())).thenReturn(1L);
        assertThrows(BusinessException.class, () -> service.refund(100L, new BigDecimal("5000.00")));
        verify(refundMapper, never()).insert(any(RefundOrder.class));
    }

    @Test
    void refund_exceedsPaidAmount_rejected() {
        when(txnMapper.selectOne(any())).thenReturn(paidTxn("PAY1", new BigDecimal("5000.00")));
        when(refundMapper.selectCount(any())).thenReturn(0L);
        assertThrows(ValidationException.class, () -> service.refund(100L, new BigDecimal("5000.01")));
        verify(refundMapper, never()).insert(any(RefundOrder.class));
    }

    @Test
    void refund_txnNotFound_rejected() {
        when(txnMapper.selectOne(any())).thenReturn(null);
        assertThrows(ResourceNotFoundException.class, () -> service.refund(100L, new BigDecimal("100.00")));
    }
}
