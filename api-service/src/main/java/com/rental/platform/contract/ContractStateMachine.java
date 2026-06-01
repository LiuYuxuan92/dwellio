package com.rental.platform.contract;

import java.util.Map;
import java.util.Set;

import com.rental.platform.common.exception.IllegalTransitionException;

/**
 * 合同状态机守卫（纯函数，需求 20.3/20.4/20.5，对应设计 Property 34）。
 *
 * <p>合法转移：</p>
 * <ul>
 *   <li>待签署 → 已签署（签署，需求 20.3）；</li>
 *   <li>已签署 → 已生效（各方完成，需求 20.4）；</li>
 *   <li>已生效 → 已归档（归档，需求 20.4）；</li>
 *   <li>待签署 → 已失效 / 已签署 → 已失效（生成后 7 自然日未完成，需求 20.5）。</li>
 * </ul>
 *
 * <p>终止态 {@code ARCHIVED}/{@code EXPIRED} 无出边。本类不依赖数据库或 Spring 容器，可被属性测试
 * （Property 34，任务 15.2）以全量 (当前态,目标态) 组合驱动。</p>
 */
public final class ContractStateMachine {

    private static final Map<String, Set<String>> TRANSITIONS = Map.of(
            ContractStatus.PENDING_SIGN, Set.of(ContractStatus.SIGNED, ContractStatus.EXPIRED),
            ContractStatus.SIGNED, Set.of(ContractStatus.EFFECTIVE, ContractStatus.EXPIRED),
            ContractStatus.EFFECTIVE, Set.of(ContractStatus.ARCHIVED),
            ContractStatus.ARCHIVED, Set.of(),
            ContractStatus.EXPIRED, Set.of());

    private ContractStateMachine() {
        throw new AssertionError("工具类禁止实例化");
    }

    /**
     * 判定转移是否合法（纯函数）。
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
     * 强制要求转移合法，否则抛非法转移异常（需求 20.5）。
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
