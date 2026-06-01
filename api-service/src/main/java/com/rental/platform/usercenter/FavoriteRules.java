package com.rental.platform.usercenter;

import java.util.Set;

/**
 * 收藏规则纯函数（收藏 add/remove 的幂等性与上限判定，需求 1.8/1.9）。
 *
 * <p>本类不依赖数据库、缓存或 Spring 容器，仅基于「承租人当前收藏状态」决定一次收藏/取消收藏操作的
 * 结果。将判定逻辑与数据访问彻底解耦，使其可被属性测试（Property 2：收藏与取消收藏的幂等性与上限，
 * 任务 5.5）以纯函数方式直接驱动，无需真实 DB（参照 {@code RbacDecision} 的同类设计）。</p>
 *
 * <p>核心语义（需求 1.8/1.9）：</p>
 * <ul>
 *   <li><b>收藏幂等</b>：对同一 (承租人, 房源) 的重复收藏不新增重复记录——已收藏则结果为
 *       {@link AddOutcome#ALREADY_EXISTS}（视为成功的无操作），收藏集合不变。</li>
 *   <li><b>上限 1000</b>：当承租人尚未收藏该房源且其当前收藏总数已达 {@link #MAX_FAVORITES} 时，
 *       收藏一个<b>新</b>房源被拒绝（{@link AddOutcome#REJECTED_CAP_EXCEEDED}）；但<b>重新收藏</b>
 *       一个已存在的收藏始终是成功的无操作（即便已达上限），因为它不增加总数。</li>
 *   <li><b>取消收藏幂等</b>：取消一个不在收藏列表中的房源保持列表不变
 *       （{@link RemoveOutcome#NOT_PRESENT}，仍视为成功）；取消一个已存在的收藏将其移除
 *       （{@link RemoveOutcome#REMOVED}）。</li>
 * </ul>
 *
 * <p>由上述规则可推出 Property 2 的三条不变量：重复收藏不产生重复记录；重复取消收藏等价于取消一次；
 * 收藏总数在任何时刻不超过 {@link #MAX_FAVORITES}。</p>
 */
public final class FavoriteRules {

    /** 单个承租人收藏总数上限（需求 1.8）。 */
    public static final int MAX_FAVORITES = 1000;

    private FavoriteRules() {
        // 工具类，禁止实例化
    }

    /**
     * 一次收藏操作的判定结果。
     */
    public enum AddOutcome {
        /** 新增了一条收藏记录（此前未收藏且未达上限）。 */
        ADDED,
        /** 该房源已被收藏，重复收藏不新增记录（幂等无操作，视为成功，需求 1.8）。 */
        ALREADY_EXISTS,
        /** 收藏新房源时总数已达上限 {@link #MAX_FAVORITES}，拒绝收藏（需求 1.8）。 */
        REJECTED_CAP_EXCEEDED
    }

    /**
     * 一次取消收藏操作的判定结果。
     */
    public enum RemoveOutcome {
        /** 移除了一条已存在的收藏记录。 */
        REMOVED,
        /** 该房源原本不在收藏列表中，列表保持不变（幂等无操作，视为成功，需求 1.9）。 */
        NOT_PRESENT
    }

    /**
     * 判定一次收藏操作的结果。
     *
     * <p>判定顺序保证「上限只约束新增」（需求 1.8）：先判断是否已收藏（已收藏即幂等无操作），
     * 仅当收藏一个新房源时才校验总数上限。</p>
     *
     * @param currentFavoriteCount 承租人当前收藏总数（应 ≥ 0）
     * @param alreadyFavorited     该房源是否已在承租人的收藏列表中
     * @return 收藏操作判定结果
     */
    public static AddOutcome decideAdd(long currentFavoriteCount, boolean alreadyFavorited) {
        if (alreadyFavorited) {
            return AddOutcome.ALREADY_EXISTS;
        }
        if (currentFavoriteCount >= MAX_FAVORITES) {
            return AddOutcome.REJECTED_CAP_EXCEEDED;
        }
        return AddOutcome.ADDED;
    }

    /**
     * 判定一次取消收藏操作的结果。
     *
     * @param present 该房源是否在承租人的收藏列表中
     * @return 取消收藏操作判定结果
     */
    public static RemoveOutcome decideRemove(boolean present) {
        return present ? RemoveOutcome.REMOVED : RemoveOutcome.NOT_PRESENT;
    }

    /**
     * 在内存收藏集合上应用一次收藏操作（纯函数式状态推进，供属性测试驱动）。
     *
     * <p>以承租人当前收藏的房源 ID 集合建模其收藏状态，按 {@link #decideAdd} 的判定结果对集合进行
     * 至多一次的变更：仅当结果为 {@link AddOutcome#ADDED} 时向集合加入该房源；
     * {@link AddOutcome#ALREADY_EXISTS} 与 {@link AddOutcome#REJECTED_CAP_EXCEEDED} 均不改变集合。
     * 由此天然满足「重复收藏不产生重复记录」与「总数 ≤ {@link #MAX_FAVORITES}」（Property 2）。</p>
     *
     * @param favorites 承租人当前收藏的房源 ID 集合（将被原地更新）
     * @param listingId 目标房源 ID
     * @return 本次收藏操作判定结果
     */
    public static AddOutcome applyAdd(Set<Long> favorites, long listingId) {
        boolean alreadyFavorited = favorites.contains(listingId);
        AddOutcome outcome = decideAdd(favorites.size(), alreadyFavorited);
        if (outcome == AddOutcome.ADDED) {
            favorites.add(listingId);
        }
        return outcome;
    }

    /**
     * 在内存收藏集合上应用一次取消收藏操作（纯函数式状态推进，供属性测试驱动）。
     *
     * <p>移除集合中的目标房源；若原本不存在则集合保持不变。由此天然满足「重复取消收藏等价于取消一次」
     * （Property 2）。</p>
     *
     * @param favorites 承租人当前收藏的房源 ID 集合（将被原地更新）
     * @param listingId 目标房源 ID
     * @return 本次取消收藏操作判定结果
     */
    public static RemoveOutcome applyRemove(Set<Long> favorites, long listingId) {
        boolean removed = favorites.remove(listingId);
        return removed ? RemoveOutcome.REMOVED : RemoveOutcome.NOT_PRESENT;
    }
}
