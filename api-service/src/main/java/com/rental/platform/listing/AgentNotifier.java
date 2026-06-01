package com.rental.platform.listing;

/**
 * 房源审核结果经纪人通知端口（需求 10.3/10.5）。
 *
 * <p>房源被驳回或被强制下架时，运营需通知归属经纪人。完整的多渠道推送与重试由
 * NotificationService（任务 17.6）实现；此处定义一个<b>窄端口</b>，使房源审核服务（任务 6.8）
 * 不直接耦合通知实现，遵循"先实现本任务、不越界实现下游服务"的原则。</p>
 *
 * <p>默认提供 {@link LoggingAgentNotifier} 作为占位实现（仅记录日志，不阻塞审核主流程）；
 * 任务 17.6 完成后可提供对接 NotificationService 的实现覆盖之。</p>
 */
public interface AgentNotifier {

    /**
     * 通知经纪人其房源的审核处置结果。
     *
     * @param agentId   归属经纪人 ID
     * @param listingId 房源 ID
     * @param action    处置动作（驳回/强制下架）
     * @param reason    原因（1–500 字符）
     */
    void notifyListingDecision(Long agentId, Long listingId, String action, String reason);
}
