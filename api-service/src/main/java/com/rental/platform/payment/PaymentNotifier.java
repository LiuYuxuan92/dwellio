package com.rental.platform.payment;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 支付成功通知端口（需求 4.2/4.9）。
 *
 * <p>首个成功回调将订单置为"已支付"时触发一次通知；重复回调不重复通知（幂等，需求 4.9/19.5）。
 * 完整多渠道推送由 NotificationService（任务 17.6）实现；此处提供日志占位实现，
 * 保证支付主流程可运行、可测试，不引入对尚未实现服务的硬依赖。</p>
 */
@Component
public class PaymentNotifier {

    private static final Logger log = LoggerFactory.getLogger(PaymentNotifier.class);

    /**
     * 通知支付成功（仅在首个成功回调时调用一次，需求 4.2）。
     *
     * @param orderId    订单 ID
     * @param platformNo 平台支付流水号
     */
    public void notifyPaid(Long orderId, String platformNo) {
        log.info("支付成功通知：订单={}, 流水号={}", orderId, platformNo);
    }
}
