package com.rental.platform.commission;

import java.util.Map;
import java.util.Set;

import com.rental.platform.common.exception.IllegalTransitionException;

/**
 * 佣金状态机守卫（纯函数，需求 22.6/22.7，对应设计 Property 30）。
 *
 * <p>佣金状态单向流转，任一时刻有且仅有一种状态。合法转移仅三种：</p>
 * <ul>
 *   <li>待结算 → 已结算；</li>
 *   <li>待结算 → 已冲销；</li>
 *   <li>已结算 → 已冲销。</li>
 * </ul>
 *
 * <p>不存在回退（已结算/已冲销 → 待结算）、自流转或从终止态 {@code REVERSED} 出发的任何转移。
 * 本类不依赖数据库或 Spring 容器，可被属性测试（Property 30，任务 12.2）以全量 (当前态,目标态) 组合驱动。</p>
 */
public final class CommissionStateMachine {

    /** 合法转移表：键为当前状态，值为允许的目标状态集合。 */
    private static final Map<String, Set<String>> TRANSITIONS = Map.of(
            CommissionStatus.PENDING_SETTLE, Set.of(
                    CommissionStatus.SETTLED, CommissionStatus.REVERSED),
            CommissionStatus.SETTLED, Set.of(CommissionStatus.REVERSED),
            CommissionStatus.REVERSED, Set.of());

    private CommissionStateMachine() {
        throw new AssertionError("工具类禁止实例化");
    }

    /**
     * 判定从当前状态到目标状态的转移是否合法（纯函数）。
     *
     * @param current 当前状态
     * @param target  目标状态
     * @return 合法返回 {@code true}
     */
    public static boolean canTransit(String current, String target) {
        if (current == null || target == null) {
            return false;
        }
        Set<String> allowed = TRANSITIONS.get(current);
        return allowed != null && allowed.contains(target);
    }

    /**
     * 强制要求转移合法，否则抛出非法转移异常（需求 22.7）。
     *
     * @param current 当前状态
     * @param target  目标状态
     * @throws IllegalTransitionException 当转移非法时
     */
    public static void requireTransit(String current, String target) {
        if (!canTransit(current, target)) {
            throw new IllegalTransitionException(current, target);
        }
    }
}
