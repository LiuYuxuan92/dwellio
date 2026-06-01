package com.rental.platform.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.concurrent.atomic.AtomicInteger;

import com.rental.platform.order.entity.OrderTransitionLog;
import com.rental.platform.order.entity.RentalOrder;
import com.rental.platform.order.mapper.OrderTransitionLogMapper;
import com.rental.platform.order.mapper.RentalOrderMapper;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

/**
 * Property 29 的属性测试：订单完成触发下游且失败不回退（任务 9.5）。
 *
 * <p>Feature: house-rental-platform, Property 29: 订单完成触发下游且失败不回退——对任意进入"已完成"的订单，
 * OrderService 触发下游计佣与记收入；任一下游失败时返回错误但订单保持"已完成"并保留触发记录供重试，
 * 绝不回退订单状态。</p>
 *
 * <p><b>Validates: Requirements 21.5, 21.6</b></p>
 *
 * <h2>测试策略</h2>
 * <p>以 {@link OrderService} 为 SUT，在 {@link RentalOrderMapper} 与 {@link OrderCompletionHandler} 边界打桩：
 * 订单初始为"已支付"，调用 {@code transition(.., COMPLETED, ..)}。注入下游处理器随机抛/不抛异常，
 * 断言无论下游成败，订单最终状态恒为"已完成"，且下游被触发恰好一次。</p>
 */
// Feature: house-rental-platform, Property 29: 订单完成触发下游且失败不回退
class OrderCompletionDownstreamPropertyTest {

    @Property(tries = 200)
    void completion_triggersDownstream_andFailureNeverRollsBack(
            @ForAll @IntRange(min = 0, max = 1) int downstreamOutcome) {
        boolean downstreamFails = downstreamOutcome == 1;

        RentalOrderMapper orderMapper = mock(RentalOrderMapper.class);
        OrderTransitionLogMapper logMapper = mock(OrderTransitionLogMapper.class);
        OrderCompletionHandler handler = mock(OrderCompletionHandler.class);

        RentalOrder order = new RentalOrder();
        order.setId(100L);
        order.setAgentId(7L);
        order.setStatus(OrderStatus.PAID);
        order.setAmount(new BigDecimal("5000.00"));
        when(orderMapper.selectById(100L)).thenReturn(order);
        // updateById 回写状态到 order，便于断言最终状态
        doAnswer(inv -> {
            RentalOrder arg = inv.getArgument(0);
            order.setStatus(arg.getStatus());
            return 1;
        }).when(orderMapper).updateById(any(RentalOrder.class));
        when(logMapper.insert(any(OrderTransitionLog.class))).thenReturn(1);

        AtomicInteger calls = new AtomicInteger();
        if (downstreamFails) {
            doThrow(new RuntimeException("下游计佣失败")).when(handler).onOrderCompleted(any(RentalOrder.class));
        } else {
            doAnswer(inv -> {
                calls.incrementAndGet();
                return null;
            }).when(handler).onOrderCompleted(any(RentalOrder.class));
        }

        OrderService service = new OrderService(orderMapper, logMapper, handler);
        RentalOrder result = service.transition(100L, OrderStatus.COMPLETED, 7L);

        // 无论下游成败，订单最终恒为"已完成"（需求 21.6：失败不回退）
        assertThat(result.getStatus())
                .as("downstreamFails=%s 时订单仍须为已完成", downstreamFails)
                .isEqualTo(OrderStatus.COMPLETED);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.COMPLETED);
        // 下游被触发恰好一次（需求 21.5）
        verify(handler, times(1)).onOrderCompleted(any(RentalOrder.class));
    }
}
