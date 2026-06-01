package com.rental.platform.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.Set;

import com.rental.platform.common.exception.IllegalTransitionException;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Property 28 的属性测试：订单状态机仅允许直接后继转移（任务 9.2）。
 *
 * <p>Feature: house-rental-platform, Property 28: 订单状态机仅允许直接后继转移——对任意 (当前状态,目标状态)
 * 组合，OrderService 接受该转移当且仅当目标状态是当前状态在规范序列中的直接后继（或合法的取消/超时分支）；
 * 对跳级、回退、自流转、终止态再流转及非法目标一律拒绝并保持订单当前状态不变。</p>
 *
 * <p><b>Validates: Requirements 21.2, 21.3, 24.4</b></p>
 *
 * <h2>测试策略</h2>
 * <p>以全部 9 个状态构成取值域，枚举 (current, target) 笛卡尔积，对照测试内独立维护的合法转移表（oracle）
 * 断言 {@link OrderStateMachine#canTransit} 与之完全一致；并断言 {@code requireTransit} 对非法转移抛
 * {@link IllegalTransitionException}、对合法转移不抛。oracle 与被测实现彼此独立编写以避免重言。</p>
 */
// Feature: house-rental-platform, Property 28: 订单状态机仅允许直接后继转移
class OrderStateMachinePropertyTest {

    private static final List<String> ALL_STATES = List.of(
            OrderStatus.PENDING_VIEWING, OrderStatus.VIEWED, OrderStatus.PENDING_SIGN,
            OrderStatus.SIGNED, OrderStatus.PENDING_PAYMENT, OrderStatus.PAID,
            OrderStatus.COMPLETED, OrderStatus.CANCELLED, OrderStatus.CONTRACT_TIMEOUT);

    /** 独立 oracle：合法转移表（与被测实现分别编写，按需求 21.1 主序列 + 取消/超时分支）。 */
    private static final Map<String, Set<String>> ORACLE = Map.ofEntries(
            Map.entry(OrderStatus.PENDING_VIEWING, Set.of(OrderStatus.VIEWED, OrderStatus.CANCELLED)),
            Map.entry(OrderStatus.VIEWED, Set.of(OrderStatus.PENDING_SIGN, OrderStatus.CANCELLED)),
            Map.entry(OrderStatus.PENDING_SIGN, Set.of(
                    OrderStatus.SIGNED, OrderStatus.CANCELLED, OrderStatus.CONTRACT_TIMEOUT)),
            Map.entry(OrderStatus.SIGNED, Set.of(
                    OrderStatus.PENDING_PAYMENT, OrderStatus.CANCELLED, OrderStatus.CONTRACT_TIMEOUT)),
            Map.entry(OrderStatus.PENDING_PAYMENT, Set.of(OrderStatus.PAID, OrderStatus.CANCELLED)),
            Map.entry(OrderStatus.PAID, Set.of(OrderStatus.COMPLETED)),
            Map.entry(OrderStatus.COMPLETED, Set.of()),
            Map.entry(OrderStatus.CANCELLED, Set.of()),
            Map.entry(OrderStatus.CONTRACT_TIMEOUT, Set.of()));

    @Property(tries = 600)
    void transitions_matchOracle(@ForAll("states") String current, @ForAll("states") String target) {
        boolean actual = OrderStateMachine.canTransit(current, target);
        boolean expected = ORACLE.get(current).contains(target);
        assertThat(actual)
                .as("%s → %s 的合法性应与独立规约一致", current, target)
                .isEqualTo(expected);

        if (expected) {
            OrderStateMachine.requireTransit(current, target);
        } else {
            assertThatThrownBy(() -> OrderStateMachine.requireTransit(current, target))
                    .as("非法转移 %s → %s 须抛 IllegalTransitionException", current, target)
                    .isInstanceOf(IllegalTransitionException.class);
        }
    }

    /** 自流转一律非法（无任一状态可流向自身）。 */
    @Property(tries = 100)
    void selfTransition_alwaysIllegal(@ForAll("states") String state) {
        assertThat(OrderStateMachine.canTransit(state, state)).isFalse();
    }

    /** 终止态无任何合法出边。 */
    @Property(tries = 100)
    void terminalStates_haveNoOutgoing(@ForAll("states") String target) {
        assertThat(OrderStateMachine.canTransit(OrderStatus.COMPLETED, target)).isFalse();
        assertThat(OrderStateMachine.canTransit(OrderStatus.CANCELLED, target)).isFalse();
        assertThat(OrderStateMachine.canTransit(OrderStatus.CONTRACT_TIMEOUT, target)).isFalse();
    }

    @Provide
    Arbitrary<String> states() {
        return Arbitraries.of(ALL_STATES);
    }
}
