package com.rental.platform.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;

import com.rental.platform.common.exception.BusinessException;
import com.rental.platform.common.exception.IllegalTransitionException;
import com.rental.platform.common.exception.ValidationException;
import com.rental.platform.commission.CommissionService;
import com.rental.platform.order.entity.OrderTransitionLog;
import com.rental.platform.order.entity.ResaleOrder;
import com.rental.platform.order.mapper.OrderTransitionLogMapper;
import com.rental.platform.order.mapper.ResaleOrderMapper;
import com.rental.platform.revenue.RevenueService;
import org.junit.jupiter.api.Test;

/**
 * {@link ResaleOrderService} 行为单元测试（任务 18.1，需求 24）。
 */
class ResaleOrderServiceTest {

    private ResaleOrderService newService(boolean enabled,
                                          ResaleOrderMapper orderMapper,
                                          OrderTransitionLogMapper logMapper,
                                          CommissionService commission,
                                          RevenueService revenue) {
        return new ResaleOrderService(enabled, orderMapper, logMapper, commission, revenue);
    }

    @Test
    void create_switchOff_rejected() {
        ResaleOrderService service = newService(false, mock(ResaleOrderMapper.class),
                mock(OrderTransitionLogMapper.class), mock(CommissionService.class), mock(RevenueService.class));
        assertThrows(BusinessException.class,
                () -> service.create(1L, 2L, 10L, 7L, new BigDecimal("1000000.00")));
    }

    @Test
    void create_switchOn_validAmount_creates() {
        ResaleOrderMapper orderMapper = mock(ResaleOrderMapper.class);
        OrderTransitionLogMapper logMapper = mock(OrderTransitionLogMapper.class);
        ResaleOrderService service = newService(true, orderMapper, logMapper,
                mock(CommissionService.class), mock(RevenueService.class));
        ResaleOrder order = service.create(1L, 2L, 10L, 7L, new BigDecimal("1000000.00"));
        assertEquals(OrderStatus.PENDING_VIEWING, order.getStatus());
        verify(orderMapper).insert(any(ResaleOrder.class));
        verify(logMapper).insert(any(OrderTransitionLog.class));
    }

    @Test
    void create_amountOutOfDomain_rejected() {
        ResaleOrderService service = newService(true, mock(ResaleOrderMapper.class),
                mock(OrderTransitionLogMapper.class), mock(CommissionService.class), mock(RevenueService.class));
        assertThrows(ValidationException.class,
                () -> service.create(1L, 2L, 10L, 7L, new BigDecimal("1000000000.00")));
    }

    @Test
    void transition_illegal_rejected_unchanged() {
        ResaleOrderMapper orderMapper = mock(ResaleOrderMapper.class);
        ResaleOrder order = order(OrderStatus.PENDING_VIEWING);
        when(orderMapper.selectById(1L)).thenReturn(order);
        ResaleOrderService service = newService(true, orderMapper,
                mock(OrderTransitionLogMapper.class), mock(CommissionService.class), mock(RevenueService.class));
        assertThrows(IllegalTransitionException.class,
                () -> service.transition(1L, OrderStatus.COMPLETED, 9L, new BigDecimal("0.1"), new BigDecimal("0.05")));
        assertEquals(OrderStatus.PENDING_VIEWING, order.getStatus());
        verify(orderMapper, never()).updateById(any(ResaleOrder.class));
    }

    @Test
    void transition_toCompleted_triggersCommissionAndRevenue() {
        ResaleOrderMapper orderMapper = mock(ResaleOrderMapper.class);
        CommissionService commission = mock(CommissionService.class);
        RevenueService revenue = mock(RevenueService.class);
        ResaleOrder order = order(OrderStatus.PAID);
        order.setAgentId(7L);
        order.setAmount(new BigDecimal("1000000.00"));
        when(orderMapper.selectById(1L)).thenReturn(order);
        ResaleOrderService service = newService(true, orderMapper,
                mock(OrderTransitionLogMapper.class), commission, revenue);

        service.transition(1L, OrderStatus.COMPLETED, 9L, new BigDecimal("0.02"), new BigDecimal("0.01"));
        assertEquals(OrderStatus.COMPLETED, order.getStatus());
        verify(commission).calculateOnOrderCompleted(eq(-1L), eq(7L), any(), eq(new BigDecimal("0.02")));
        verify(revenue).recordResaleCommission(eq(1L), any());
    }

    private ResaleOrder order(String status) {
        ResaleOrder o = new ResaleOrder();
        o.setId(1L);
        o.setBuyerId(1L);
        o.setSellerId(2L);
        o.setListingId(10L);
        o.setStatus(status);
        o.setAmount(new BigDecimal("1000000.00"));
        return o;
    }
}
