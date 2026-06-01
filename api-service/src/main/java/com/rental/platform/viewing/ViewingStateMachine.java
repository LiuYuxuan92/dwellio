package com.rental.platform.viewing;

import java.util.Map;
import java.util.Set;

/**
 * 带看状态机守卫（纯函数，需求 3.3/3.8/7.2/7.5，对应设计 Property 9）。
 *
 * <p>集中定义带看状态的<b>全部</b>合法转移，所有状态变更操作（确认/改约/反馈/取消/逾期跟进）均须经
 * {@link #canTransit}/{@link #requireTransit} 裁决，杜绝非法转移。本类不依赖数据库或 Spring 容器，
 * 可被属性测试（Property 9，任务 7.4）以全量 (当前状态,目标状态) 组合直接驱动。</p>
 *
 * <h2>合法转移图</h2>
 * <ul>
 *   <li>{@code PENDING_CONFIRM → CONFIRMED}（经纪人确认，需求 7.2）；</li>
 *   <li>{@code PENDING_CONFIRM → PENDING_CONFIRM}（改约：重置期望时间仍为待确认，需求 7.3）；</li>
 *   <li>{@code PENDING_CONFIRM → CANCELLED}（承租人取消，需求 3.3）；</li>
 *   <li>{@code CONFIRMED → COMPLETED}（经纪人录反馈，需求 7.4）；</li>
 *   <li>{@code CONFIRMED → CANCELLED}（承租人取消，需求 3.3）；</li>
 *   <li>{@code CONFIRMED → FOLLOW_UP}（逾期未录结果，需求 7.8）。</li>
 * </ul>
 *
 * <p>终止态 {@code COMPLETED}/{@code CANCELLED}/{@code FOLLOW_UP} 不允许再流转；自流转仅
 * {@code PENDING_CONFIRM → PENDING_CONFIRM}（改约）合法，其余自流转非法。</p>
 */
public final class ViewingStateMachine {

    /** 合法转移表：键为当前状态，值为允许的目标状态集合。 */
    private static final Map<String, Set<String>> TRANSITIONS = Map.of(
            ViewingStatus.PENDING_CONFIRM, Set.of(
                    ViewingStatus.CONFIRMED,
                    ViewingStatus.PENDING_CONFIRM,
                    ViewingStatus.CANCELLED),
            ViewingStatus.CONFIRMED, Set.of(
                    ViewingStatus.COMPLETED,
                    ViewingStatus.CANCELLED,
                    ViewingStatus.FOLLOW_UP),
            ViewingStatus.COMPLETED, Set.of(),
            ViewingStatus.CANCELLED, Set.of(),
            ViewingStatus.FOLLOW_UP, Set.of());

    private ViewingStateMachine() {
        throw new AssertionError("工具类禁止实例化");
    }

    /**
     * 判定从当前状态到目标状态的转移是否合法（纯函数）。
     *
     * @param current 当前状态
     * @param target  目标状态
     * @return 合法返回 {@code true}；当前状态未知、目标未知或不在合法集合中返回 {@code false}
     */
    public static boolean canTransit(String current, String target) {
        if (current == null || target == null) {
            return false;
        }
        Set<String> allowed = TRANSITIONS.get(current);
        return allowed != null && allowed.contains(target);
    }

    /**
     * 强制要求转移合法，否则抛出非法转移异常（需求 3.3/3.8/7.2/7.5）。
     *
     * @param current 当前状态
     * @param target  目标状态
     * @throws com.rental.platform.common.exception.IllegalTransitionException 当转移非法时
     */
    public static void requireTransit(String current, String target) {
        if (!canTransit(current, target)) {
            throw new com.rental.platform.common.exception.IllegalTransitionException(current, target);
        }
    }
}
