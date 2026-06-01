package com.rental.platform.order;

import com.rental.platform.order.entity.RentalOrder;

/**
 * 订单完成下游触发端口（需求 21.5/21.6）。
 *
 * <p>订单进入"已完成"时，需触发 CommissionService 计佣与 RevenueService 记房租收入。完整实现由
 * 佣金服务（任务 12）与收益服务（任务 14）落地并组装（任务 9.4）；此处定义窄端口，使订单状态机推进
 * 不直接耦合下游服务。</p>
 *
 * <h2>失败语义（需求 21.6）</h2>
 * <p>下游计佣/记收入失败<b>不得</b>回退订单"已完成"状态：实现应捕获下游异常、记录待重试，并保证订单
 * 保持"已完成"。默认占位实现 {@link NoopOrderCompletionHandler} 不做任何事（待 9.4 提供真实组装实现覆盖）。</p>
 */
public interface OrderCompletionHandler {

    /**
     * 订单进入"已完成"后触发下游计佣与记收入。
     *
     * @param order 已完成的订单
     */
    void onOrderCompleted(RentalOrder order);
}
