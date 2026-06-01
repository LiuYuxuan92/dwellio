package com.rental.platform.viewing;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

/**
 * {@link ViewingNotifier} 的占位实现：仅记录日志，不阻塞带看主流程。
 *
 * <p>在 NotificationService（任务 17.6）完成前，带看的预约/取消/确认/改约通知以日志方式落地，
 * 保证主流程可运行、可测试且不引入对尚未实现服务的硬依赖。任务 17.6 完成后可提供对接三渠道推送的
 * {@link ViewingNotifier} Bean，以 {@code @ConditionalOnMissingBean} 自动覆盖本占位实现。</p>
 */
@Component
@ConditionalOnMissingBean(ViewingNotifier.class)
public class LoggingViewingNotifier implements ViewingNotifier {

    private static final Logger log = LoggerFactory.getLogger(LoggingViewingNotifier.class);

    @Override
    public void notifyAgentReservation(Long agentId, Long viewingId) {
        log.info("带看预约通知：经纪人={}, 带看={}", agentId, viewingId);
    }

    @Override
    public void notifyAgentCancellation(Long agentId, Long viewingId) {
        log.info("带看取消通知：经纪人={}, 带看={}", agentId, viewingId);
    }

    @Override
    public void notifyTenantConfirmation(Long tenantId, Long viewingId) {
        log.info("带看确认通知：承租人={}, 带看={}", tenantId, viewingId);
    }

    @Override
    public void notifyTenantReschedule(Long tenantId, Long viewingId) {
        log.info("带看改约通知：承租人={}, 带看={}", tenantId, viewingId);
    }
}
