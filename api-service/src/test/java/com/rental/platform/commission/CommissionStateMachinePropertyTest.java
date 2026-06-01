package com.rental.platform.commission;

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
 * Property 30 的属性测试：佣金状态机单向流转（任务 12.2）。
 *
 * <p>Feature: house-rental-platform, Property 30: 佣金状态机单向流转——对任意佣金，其在任一时刻有且仅有一种
 * 状态，且仅允许"待结算→已结算""待结算→已冲销""已结算→已冲销"三种单向转移；其余（含回退、自流转、
 * 终止态再流转）一律拒绝。</p>
 *
 * <p><b>Validates: Requirements 22.6, 22.7</b></p>
 */
// Feature: house-rental-platform, Property 30: 佣金状态机单向流转
class CommissionStateMachinePropertyTest {

    private static final List<String> ALL_STATES = List.of(
            CommissionStatus.PENDING_SETTLE, CommissionStatus.SETTLED, CommissionStatus.REVERSED);

    /** 独立 oracle：合法转移表（与被测实现分别编写）。 */
    private static final Map<String, Set<String>> ORACLE = Map.of(
            CommissionStatus.PENDING_SETTLE, Set.of(CommissionStatus.SETTLED, CommissionStatus.REVERSED),
            CommissionStatus.SETTLED, Set.of(CommissionStatus.REVERSED),
            CommissionStatus.REVERSED, Set.of());

    @Property(tries = 300)
    void transitions_matchOracle(@ForAll("states") String current, @ForAll("states") String target) {
        boolean actual = CommissionStateMachine.canTransit(current, target);
        boolean expected = ORACLE.get(current).contains(target);
        assertThat(actual)
                .as("%s → %s 的合法性应与独立规约一致", current, target)
                .isEqualTo(expected);

        if (expected) {
            CommissionStateMachine.requireTransit(current, target);
        } else {
            assertThatThrownBy(() -> CommissionStateMachine.requireTransit(current, target))
                    .isInstanceOf(IllegalTransitionException.class);
        }
    }

    /** 自流转一律非法；REVERSED 为终止态无出边；不存在回退到待结算。 */
    @Property(tries = 100)
    void noSelfLoop_noBackwards_terminalReversed(@ForAll("states") String state) {
        assertThat(CommissionStateMachine.canTransit(state, state)).isFalse();
        assertThat(CommissionStateMachine.canTransit(state, CommissionStatus.PENDING_SETTLE)).isFalse();
        assertThat(CommissionStateMachine.canTransit(CommissionStatus.REVERSED, state)).isFalse();
    }

    @Provide
    Arbitrary<String> states() {
        return Arbitraries.of(ALL_STATES);
    }
}
