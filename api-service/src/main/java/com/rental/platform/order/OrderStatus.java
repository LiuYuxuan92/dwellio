package com.rental.platform.order;

/**
 * 订单状态（OrderService 全域共享，需求 21）。
 *
 * <p>规范主序列（唯一初始 {@link #PENDING_VIEWING}、唯一终止 {@link #COMPLETED}）：</p>
 * <pre>
 * 待带看 → 已带看 → 待签约 → 已签约 → 待支付 → 已支付 → 已完成
 * </pre>
 *
 * <p>额外两个分支终止态：{@link #CANCELLED}（取消操作触发）、{@link #CONTRACT_TIMEOUT}
 * （进入签约阶段 72h 未完成签约触发）。取值与数据模型 {@code rental_order.status} 一致。</p>
 */
public final class OrderStatus {

    /** 待带看（唯一初始态）。 */
    public static final String PENDING_VIEWING = "PENDING_VIEWING";

    /** 已带看。 */
    public static final String VIEWED = "VIEWED";

    /** 待签约（进入签约阶段，72h 超时计时起点）。 */
    public static final String PENDING_SIGN = "PENDING_SIGN";

    /** 已签约。 */
    public static final String SIGNED = "SIGNED";

    /** 待支付。 */
    public static final String PENDING_PAYMENT = "PENDING_PAYMENT";

    /** 已支付。 */
    public static final String PAID = "PAID";

    /** 已完成（唯一终止态，触发计佣 + 记收入）。 */
    public static final String COMPLETED = "COMPLETED";

    /** 已取消（分支终止态）。 */
    public static final String CANCELLED = "CANCELLED";

    /** 签约超时（分支终止态，进入签约阶段 72h 未签约）。 */
    public static final String CONTRACT_TIMEOUT = "CONTRACT_TIMEOUT";

    private OrderStatus() {
        throw new AssertionError("常量类禁止实例化");
    }
}
