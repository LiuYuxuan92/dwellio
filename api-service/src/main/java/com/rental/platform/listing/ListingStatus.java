package com.rental.platform.listing;

/**
 * 房源状态常量（ListingService 全域共享）。
 *
 * <p>集中定义房源 {@code status} 字段的合法取值，避免在检索（承租人视角，需求 2）、
 * 房源管理（经纪人视角，需求 6）与审核（运营视角，需求 10）等多处散落魔法字符串。
 * 取值与数据模型 {@code listing.status} 定义一致。</p>
 *
 * <table border="1">
 *   <caption>房源状态取值</caption>
 *   <tr><th>常量</th><th>含义</th></tr>
 *   <tr><td>{@link #PENDING_AUDIT}</td><td>待审核（新建或编辑后等待运营审核）</td></tr>
 *   <tr><td>{@link #ON_RENT}</td><td>在租（审核通过，承租人可检索可见）</td></tr>
 *   <tr><td>{@link #REJECTED}</td><td>已驳回（审核未通过）</td></tr>
 *   <tr><td>{@link #OFFLINE}</td><td>已下架（经纪人下架或运营强制下架，移出检索）</td></tr>
 * </table>
 *
 * <p>本类为不可实例化的常量持有类。</p>
 */
public final class ListingStatus {

    /** 待审核：新建房源或编辑后重置的初始状态（需求 6.1/6.3）。 */
    public static final String PENDING_AUDIT = "PENDING_AUDIT";

    /** 在租：审核通过后对承租人检索可见的状态（需求 10.2，承租人检索仅返回该状态，需求 2.1）。 */
    public static final String ON_RENT = "ON_RENT";

    /** 已驳回：运营审核未通过的状态（需求 10.3）。 */
    public static final String REJECTED = "REJECTED";

    /** 已下架：下架后移出承租人检索结果的状态（需求 6.4/10.5）。 */
    public static final String OFFLINE = "OFFLINE";

    private ListingStatus() {
        throw new AssertionError("常量类禁止实例化");
    }

    /**
     * 判断给定状态是否为"在租"。
     *
     * <p>承租人视角的检索、地图找房、关键字搜索与详情仅暴露在租房源（需求 2.1/2.4/2.5/2.6/2.7），
     * 本方法集中该判定以避免散落的字符串比较。</p>
     *
     * @param status 房源状态，允许为 {@code null}
     * @return 当且仅当 {@code status} 等于 {@link #ON_RENT} 时返回 {@code true}
     */
    public static boolean isOnRent(String status) {
        return ON_RENT.equals(status);
    }
}
