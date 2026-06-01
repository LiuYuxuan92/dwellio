package com.rental.platform.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

/**
 * {@link NotificationService.Sender} 的占位实现：记录日志并视为投递成功，<b>不发起真实渠道调用</b>。
 *
 * <p>在对接真实站内信/短信/订阅消息网关前，以日志方式落地投递，保证消息主流程可运行与测试。
 * 以 {@code @ConditionalOnMissingBean} 装配，生产可提供对接真实网关的 Sender 覆盖之。</p>
 */
@Component
@ConditionalOnMissingBean(NotificationService.Sender.class)
public class LoggingSender implements NotificationService.Sender {

    private static final Logger log = LoggerFactory.getLogger(LoggingSender.class);

    @Override
    public boolean deliver(String channel, Long receiverId, String content) {
        log.info("消息投递：渠道={}, 接收人={}, 内容长度={}", channel, receiverId,
                content == null ? 0 : content.length());
        return true;
    }
}
