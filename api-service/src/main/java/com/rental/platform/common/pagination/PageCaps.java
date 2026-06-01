package com.rental.platform.common.pagination;

/**
 * 各接口分页上限常量集中定义。
 *
 * <p>需求文档对不同列表接口规定了不同的每页上限，本类将其集中为命名常量，
 * 避免散落的魔法数字，并便于在创建 {@link PageRequest} 时按接口选择对应上限。</p>
 *
 * <ul>
 *   <li>{@link #DEFAULT_SIZE}：统一默认每页条数 20（需求 2.2 等）。</li>
 *   <li>{@link #LIST_MAX}：通用列表上限 100（需求 2.2、9.1、11.1）。</li>
 *   <li>{@link #FAVORITE_MAX}：收藏/历史/租约/支付记录列表上限 20（需求 1.7、4.5）。</li>
 *   <li>{@link #PENDING_AUDIT_MAX}：待审核房源上限 50（需求 10.1）。</li>
 *   <li>{@link #MAP_POINT_MAX}：地图坐标点上限 500（需求 2.6）。</li>
 *   <li>{@link #BANNER_MAX}：生效 Banner 上限 10（需求 12.2）。</li>
 *   <li>{@link #FEATURED_MAX}：首页推荐位上限 20（需求 12.5）。</li>
 *   <li>{@link #LEDGER_MAX}：总账分录上限 100（需求 14.3）。</li>
 * </ul>
 */
public final class PageCaps {

    /** 统一默认每页条数。 */
    public static final int DEFAULT_SIZE = 20;

    /** 通用列表每页上限（需求 2.2、9.1、11.1）。 */
    public static final int LIST_MAX = 100;

    /** 收藏/历史/租约/支付记录每页上限（需求 1.7、4.5）。 */
    public static final int FAVORITE_MAX = 20;

    /** 待审核房源每页上限（需求 10.1）。 */
    public static final int PENDING_AUDIT_MAX = 50;

    /** 地图视野坐标点单次返回上限（需求 2.6）。 */
    public static final int MAP_POINT_MAX = 500;

    /** 生效中 Banner 单次返回上限（需求 12.2）。 */
    public static final int BANNER_MAX = 10;

    /** 首页推荐位同时展示上限（需求 12.5）。 */
    public static final int FEATURED_MAX = 20;

    /** 总账分录每页上限（需求 14.3）。 */
    public static final int LEDGER_MAX = 100;

    private PageCaps() {
        // 常量类，禁止实例化
    }
}
