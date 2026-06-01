package com.rental.platform.order;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

import com.rental.platform.order.entity.RentalOrder;

/**
 * {@link OrderCompletionHandler} 的占位实现：仅记录日志，不触发下游。
 *
 * <p>在佣金服务（任务 12）、收益服务（任务 14）与组装（任务 9.4）完成前，订单完成不触发真实下游，
 * 保证订单状态机可独立运行与测试且不引入对尚未实现服务的硬依赖。任务 9.4 完成后提供对接
 * CommissionService + RevenueService 的实现，以 {@code @ConditionalOnMissingBean} 自动覆盖本占位。</p>
 */
@Component
@ConditionalOnMissingBean(OrderCompletionHandler.class)
public class NoopOrderCompletionHandler implements OrderCompletionHandler {

    private static final Logger log = LoggerFactory.getLogger(NoopOrderCompletionHandler.class);

    @Override
    public void onOrderCompleted(RentalOrder order) {
        log.info("订单完成（占位下游，未触发计佣/记收入）：订单={}", order == null ? null : order.getId());
    }
}
