package com.rental.platform.listing;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

/**
 * {@link AgentNotifier} 的占位实现：仅记录日志，不阻塞审核主流程。
 *
 * <p>在 NotificationService（任务 17.6）完成前，房源审核（任务 6.8）的驳回/强制下架通知以日志方式
 * 落地，保证主流程可运行、可测试且不引入对尚未实现服务的硬依赖。任务 17.6 完成后可提供对接
 * 三渠道推送的 {@link AgentNotifier} Bean，以 {@code @ConditionalOnMissingBean} 自动覆盖本占位实现。</p>
 */
@Component
@ConditionalOnMissingBean(AgentNotifier.class)
public class LoggingAgentNotifier implements AgentNotifier {

    private static final Logger log = LoggerFactory.getLogger(LoggingAgentNotifier.class);

    @Override
    public void notifyListingDecision(Long agentId, Long listingId, String action, String reason) {
        log.info("房源审核通知：经纪人={}, 房源={}, 处置={}, 原因={}", agentId, listingId, action, reason);
    }
}
