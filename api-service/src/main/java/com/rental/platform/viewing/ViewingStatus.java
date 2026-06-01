package com.rental.platform.viewing;

/**
 * 带看状态（ViewingService 全域共享，需求 3/7）。
 *
 * <p>取值与数据模型 {@code viewing.status} 一致：</p>
 * <table border="1">
 *   <caption>带看状态取值</caption>
 *   <tr><th>常量</th><th>含义</th></tr>
 *   <tr><td>{@link #PENDING_CONFIRM}</td><td>待确认（承租人预约后初始态）</td></tr>
 *   <tr><td>{@link #CONFIRMED}</td><td>已确认（经纪人确认）</td></tr>
 *   <tr><td>{@link #COMPLETED}</td><td>已完成（经纪人录入反馈）</td></tr>
 *   <tr><td>{@link #CANCELLED}</td><td>已取消（承租人取消）</td></tr>
 *   <tr><td>{@link #FOLLOW_UP}</td><td>待跟进（已确认带看逾期未录结果）</td></tr>
 * </table>
 */
public final class ViewingStatus {

    /** 待确认：承租人预约后的初始状态（需求 3.1）。 */
    public static final String PENDING_CONFIRM = "PENDING_CONFIRM";

    /** 已确认：经纪人确认带看（需求 7.2）。 */
    public static final String CONFIRMED = "CONFIRMED";

    /** 已完成：经纪人录入带看反馈后（需求 7.4）。 */
    public static final String COMPLETED = "COMPLETED";

    /** 已取消：承租人取消带看（需求 3.3）。 */
    public static final String CANCELLED = "CANCELLED";

    /** 待跟进：已确认带看时间过去 >24h 且未录结果（需求 7.8）。 */
    public static final String FOLLOW_UP = "FOLLOW_UP";

    private ViewingStatus() {
        throw new AssertionError("常量类禁止实例化");
    }
}
