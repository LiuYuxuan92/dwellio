package com.rental.platform.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.rental.platform.common.exception.IllegalTransitionException;
import com.rental.platform.common.exception.ResourceNotFoundException;
import com.rental.platform.common.exception.ValidationException;
import com.rental.platform.order.entity.OrderTransitionLog;
import com.rental.platform.order.entity.RentalOrder;
import com.rental.platform.order.mapper.OrderTransitionLogMapper;
import com.rental.platform.order.mapper.RentalOrderMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link OrderService} 行为单元测试（任务 9.1/9.3/9.4，需求 8/11/21）。
 */
class OrderServiceTest {

    private RentalOrderMapper orderMapper;
    private OrderTransitionLogMapper logMapper;
    private OrderCompletionHandler handler;
    private OrderService service;

    @BeforeEach
    void setUp() {
        orderMapper = mock(RentalOrderMapper.class);
        logMapper = mock(OrderTransitionLogMapper.class);
        handler = mock(OrderCompletionHandler.class);
        service = new OrderService(orderMapper, logMapper, handler);
        when(logMapper.insert(any(OrderTransitionLog.class))).thenReturn(1);
        doAnswer(inv -> 1).when(orderMapper).updateById(any(RentalOrder.class));
    }

    // ---- 建单（需求 8.1/8.2） ----

    @Test
    void create_validAmount_createsPendingViewing_andLogs() {
        RentalOrder order = service.createFromViewing(50L, 7L, 1L, 10L, new BigDecimal("5000.00"));
        assertEquals(OrderStatus.PENDING_VIEWING, order.getStatus());
        assertEquals(7L, order.getAgentId());
        verify(orderMapper).insert(any(RentalOrder.class));
        verify(logMapper).insert(any(OrderTransitionLog.class)); // 建单流转日志
    }

    @Test
    void create_amountBelowMin_rejected() {
        assertThrows(ValidationException.class,
                () -> service.createFromViewing(50L, 7L, 1L, 10L, new BigDecimal("0.00")));
        verify(orderMapper, never()).insert(any(RentalOrder.class));
    }

    @Test
    void create_amountAboveMax_rejected() {
        assertThrows(ValidationException.class,
                () -> service.createFromViewing(50L, 7L, 1L, 10L, new BigDecimal("100000000.00")));
        verify(orderMapper, never()).insert(any(RentalOrder.class));
    }

    // ---- 状态机推进（需求 21.2/21.3/21.7） ----

    @Test
    void transition_directSuccessor_succeeds_andLogs() {
        RentalOrder order = order(1L, OrderStatus.PENDING_VIEWING);
        when(orderMapper.selectById(1L)).thenReturn(order);
        RentalOrder result = service.transition(1L, OrderStatus.VIEWED, 7L);
        assertEquals(OrderStatus.VIEWED, result.getStatus());
        verify(logMapper).insert(any(OrderTransitionLog.class));
    }

    @Test
    void transition_skipLevel_rejected_andUnchanged() {
        RentalOrder order = order(1L, OrderStatus.PENDING_VIEWING);
        when(orderMapper.selectById(1L)).thenReturn(order);
        assertThrows(IllegalTransitionException.class,
                () -> service.transition(1L, OrderStatus.PENDING_PAYMENT, 7L));
        assertEquals(OrderStatus.PENDING_VIEWING, order.getStatus());
        verify(orderMapper, never()).updateById(any(RentalOrder.class));
    }

    @Test
    void transition_enteringPendingSign_setsContractEnterTime() {
        RentalOrder order = order(1L, OrderStatus.VIEWED);
        when(orderMapper.selectById(1L)).thenReturn(order);
        RentalOrder result = service.transition(1L, OrderStatus.PENDING_SIGN, 7L);
        assertEquals(OrderStatus.PENDING_SIGN, result.getStatus());
        org.junit.jupiter.api.Assertions.assertNotNull(result.getContractEnterTime());
    }

    @Test
    void transition_toCompleted_triggersDownstream() {
        RentalOrder order = order(1L, OrderStatus.PAID);
        when(orderMapper.selectById(1L)).thenReturn(order);
        service.transition(1L, OrderStatus.COMPLETED, 7L);
        verify(handler, times(1)).onOrderCompleted(any(RentalOrder.class));
    }

    @Test
    void transition_nonExistent_throwsNotFound() {
        when(orderMapper.selectById(404L)).thenReturn(null);
        assertThrows(ResourceNotFoundException.class,
                () -> service.transition(404L, OrderStatus.VIEWED, 7L));
    }

    // ---- 签约超时（需求 11.6） ----

    @Test
    void expireContractTimeouts_movesStaleSigningOrdersToTimeout() {
        RentalOrder stale = order(1L, OrderStatus.PENDING_SIGN);
        stale.setContractEnterTime(LocalDateTime.now().minusHours(80));
        when(orderMapper.selectList(any())).thenReturn(List.of(stale));
        int count = service.expireContractTimeouts(LocalDateTime.now());
        assertEquals(1, count);
        assertEquals(OrderStatus.CONTRACT_TIMEOUT, stale.getStatus());
        verify(logMapper).insert(any(OrderTransitionLog.class));
    }

    // ---- 后台筛选（需求 11.1） ----

    @Test
    void listForAdmin_rangeOver365Days_rejected() {
        LocalDateTime start = LocalDateTime.of(2025, 1, 1, 0, 0);
        LocalDateTime end = start.plusDays(366);
        assertThrows(ValidationException.class,
                () -> service.listForAdmin(null, null, start, end, 1, 20));
    }

    @Test
    void listForAdmin_startAfterEnd_rejected() {
        LocalDateTime start = LocalDateTime.of(2025, 6, 1, 0, 0);
        LocalDateTime end = LocalDateTime.of(2025, 1, 1, 0, 0);
        assertThrows(ValidationException.class,
                () -> service.listForAdmin(null, null, start, end, 1, 20));
    }

    private RentalOrder order(long id, String status) {
        RentalOrder o = new RentalOrder();
        o.setId(id);
        o.setAgentId(7L);
        o.setStatus(status);
        o.setAmount(new BigDecimal("5000.00"));
        return o;
    }
}
