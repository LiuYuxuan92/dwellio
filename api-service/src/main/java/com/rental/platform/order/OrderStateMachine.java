package com.rental.platform.order;

import java.util.Map;
import java.util.Set;

import com.rental.platform.common.exception.IllegalTransitionException;

/**
 * 订单状态机守卫（纯函数，需求 21.2/21.3/21.4/24.4，对应设计 Property 28）。
 *
 * <p>集中定义租赁订单（及开启时的二手交易订单）的<b>全部</b>合法转移。规范主序列只允许推进到<b>直接
 * 后继</b>；跳级、回退、自流转、终止态再流转、非法目标一律拒绝并保持原状。异常分支 {@code CANCELLED}
 * 与 {@code CONTRACT_TIMEOUT} 仅由取消操作或 72h 超时触发。本类不依赖数据库或 Spring 容器，可被属性
 * 测试（Property 28，任务 9.2）以全量 (当前状态,目标状态) 组合直接驱动。</p>
 *
 * <h2>合法转移图（需求 21.1 + 异常分支）</h2>
 * <ul>
 *   <li>主序列直接后继：待带看→已带看→待签约→已签约→待支付→已支付→已完成；</li>
 *   <li>取消分支：{待带看,已带看,待签约,已签约,待支付} → 已取消；</li>
 *   <li>签约超时分支：{待签约,已签约} → 签约超时。</li>
 * </ul>
 *
 * <p>终止态 {@code COMPLETED}/{@code CANCELLED}/{@code CONTRACT_TIMEOUT} 无任何出边（不可再流转）。
 * 自流转一律非法（含主序列各态指向自身）。</p>
 */
public final class OrderStateMachine {

    /** 合法转移表：键为当前状态，值为允许的目标状态集合。 */
    private static final Map<String, Set<String>> TRANSITIONS = Map.of(
            OrderStatus.PENDING_VIEWING, Set.of(OrderStatus.VIEWED, OrderStatus.CANCELLED),
            OrderStatus.VIEWED, Set.of(OrderStatus.PENDING_SIGN, OrderStatus.CANCELLED),
            OrderStatus.PENDING_SIGN, Set.of(
                    OrderStatus.SIGNED, OrderStatus.CANCELLED, OrderStatus.CONTRACT_TIMEOUT),
            OrderStatus.SIGNED, Set.of(
                    OrderStatus.PENDING_PAYMENT, OrderStatus.CANCELLED, OrderStatus.CONTRACT_TIMEOUT),
            OrderStatus.PENDING_PAYMENT, Set.of(OrderStatus.PAID, OrderStatus.CANCELLED),
            OrderStatus.PAID, Set.of(OrderStatus.COMPLETED),
            OrderStatus.COMPLETED, Set.of(),
            OrderStatus.CANCELLED, Set.of(),
            OrderStatus.CONTRACT_TIMEOUT, Set.of());

    private OrderStateMachine() {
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
     * 强制要求转移合法，否则抛出非法转移异常（需求 21.3/21.4）。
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

    /**
     * 判定某状态是否为终止态（无任何合法出边）。
     *
     * @param status 状态
     * @return 终止态返回 {@code true}
     */
    public static boolean isTerminal(String status) {
        Set<String> allowed = TRANSITIONS.get(status);
        return allowed != null && allowed.isEmpty();
    }
}
