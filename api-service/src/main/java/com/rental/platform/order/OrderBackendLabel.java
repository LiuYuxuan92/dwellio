package com.rental.platform.order;

import java.util.List;
import java.util.Map;

/**
 * 后台订单筛选标签与内部状态的映射（需求 11.1 与 21.1 词表统一）。
 *
 * <p>需求 11.1 的后台筛选标签集为 {@code 待支付/已支付/签约中/已完成/已取消/签约超时}，其中"签约中"
 * 对应内部规范状态机的 {@code 待签约 + 已签约} 两个阶段。本类集中维护该映射，供后台订单分页按标签筛选。</p>
 */
public final class OrderBackendLabel {

    /** 后台标签：待支付。 */
    public static final String PENDING_PAYMENT = "PENDING_PAYMENT";

    /** 后台标签：已支付。 */
    public static final String PAID = "PAID";

    /** 后台标签：签约中（= 待签约 + 已签约）。 */
    public static final String SIGNING = "SIGNING";

    /** 后台标签：已完成。 */
    public static final String COMPLETED = "COMPLETED";

    /** 后台标签：已取消。 */
    public static final String CANCELLED = "CANCELLED";

    /** 后台标签：签约超时。 */
    public static final String CONTRACT_TIMEOUT = "CONTRACT_TIMEOUT";

    /** 后台标签 → 内部状态集合的映射。 */
    private static final Map<String, List<String>> LABEL_TO_STATES = Map.of(
            PENDING_PAYMENT, List.of(OrderStatus.PENDING_PAYMENT),
            PAID, List.of(OrderStatus.PAID),
            SIGNING, List.of(OrderStatus.PENDING_SIGN, OrderStatus.SIGNED),
            COMPLETED, List.of(OrderStatus.COMPLETED),
            CANCELLED, List.of(OrderStatus.CANCELLED),
            CONTRACT_TIMEOUT, List.of(OrderStatus.CONTRACT_TIMEOUT));

    private OrderBackendLabel() {
        throw new AssertionError("常量类禁止实例化");
    }

    /**
     * 将后台筛选标签解析为对应的内部状态集合。
     *
     * @param label 后台筛选标签，{@code null} 或未知标签返回空列表（表示不按状态筛选）
     * @return 对应的内部状态列表；未知标签返回空列表
     */
    public static List<String> toInternalStates(String label) {
        if (label == null) {
            return List.of();
        }
        return LABEL_TO_STATES.getOrDefault(label, List.of());
    }
}
