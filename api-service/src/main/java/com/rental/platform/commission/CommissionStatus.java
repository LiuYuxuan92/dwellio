package com.rental.platform.commission;

/**
 * 佣金状态（CommissionService 全域共享，需求 22.7）。
 *
 * <p>单向流转，任一时刻有且仅有一种状态：</p>
 * <ul>
 *   <li>{@link #PENDING_SETTLE}（待结算）→ {@link #SETTLED}（已结算）；</li>
 *   <li>{@link #PENDING_SETTLE}（待结算）→ {@link #REVERSED}（已冲销）；</li>
 *   <li>{@link #SETTLED}（已结算）→ {@link #REVERSED}（已冲销）。</li>
 * </ul>
 */
public final class CommissionStatus {

    /** 待结算（订单完成计佣后的初始态）。 */
    public static final String PENDING_SETTLE = "PENDING_SETTLE";

    /** 已结算（结算单发放后）。 */
    public static final String SETTLED = "SETTLED";

    /** 已冲销（订单退款/取消触发）。 */
    public static final String REVERSED = "REVERSED";

    private CommissionStatus() {
        throw new AssertionError("常量类禁止实例化");
    }
}
