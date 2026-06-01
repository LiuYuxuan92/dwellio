package com.rental.platform.viewing;

/**
 * 带看事件通知端口（需求 3.4/7.2/7.3）。
 *
 * <p>带看预约、取消、确认、改约等事件需在 5 秒内通知对应方。完整的多渠道推送与重试由
 * NotificationService（任务 17.6）实现；此处定义窄端口，使带看服务不直接耦合通知实现
 * （遵循"先实现本任务、不越界实现下游服务"原则）。默认占位实现 {@link LoggingViewingNotifier}
 * 仅记录日志，任务 17.6 完成后可提供对接 NotificationService 的实现覆盖之。</p>
 */
public interface ViewingNotifier {

    /** 通知经纪人有新的带看预约（需求 3.4）。 */
    void notifyAgentReservation(Long agentId, Long viewingId);

    /** 通知经纪人带看被取消（需求 3.4）。 */
    void notifyAgentCancellation(Long agentId, Long viewingId);

    /** 通知承租人带看已确认（需求 7.2）。 */
    void notifyTenantConfirmation(Long tenantId, Long viewingId);

    /** 通知承租人带看已改约（需求 7.3）。 */
    void notifyTenantReschedule(Long tenantId, Long viewingId);
}
