package com.rental.platform.viewing;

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
 * Property 9 的属性测试：带看状态机仅允许合法转移（任务 7.4）。
 *
 * <p>Feature: house-rental-platform, Property 9: 带看状态机仅允许合法转移——对任意 (当前状态, 目标状态) 组合，
 * {@link ViewingStateMachine} 仅接受合法转移，非法转移一律拒绝；{@link ViewingStateMachine#requireTransit}
 * 对非法转移抛 {@link IllegalTransitionException}。</p>
 *
 * <p><b>Validates: Requirements 3.3, 3.8, 7.2, 7.5</b></p>
 *
 * <h2>测试策略</h2>
 * <p>以全部 5 个状态构成的取值域，枚举 (current, target) 笛卡尔积，对照测试内独立维护的合法转移表
 * （oracle）断言 {@link ViewingStateMachine#canTransit} 的判定与之完全一致；并断言 {@code requireTransit}
 * 对非法转移抛异常、对合法转移不抛异常。oracle 与被测实现彼此独立编写，避免重言。</p>
 */
// Feature: house-rental-platform, Property 9: 带看状态机仅允许合法转移
class ViewingStateMachinePropertyTest {

    private static final List<String> ALL_STATES = List.of(
            ViewingStatus.PENDING_CONFIRM,
            ViewingStatus.CONFIRMED,
            ViewingStatus.COMPLETED,
            ViewingStatus.CANCELLED,
            ViewingStatus.FOLLOW_UP);

    /** 独立 oracle：合法转移表（与被测实现分别编写）。 */
    private static final Map<String, Set<String>> ORACLE = Map.of(
            ViewingStatus.PENDING_CONFIRM, Set.of(
                    ViewingStatus.CONFIRMED, ViewingStatus.PENDING_CONFIRM, ViewingStatus.CANCELLED),
            ViewingStatus.CONFIRMED, Set.of(
                    ViewingStatus.COMPLETED, ViewingStatus.CANCELLED, ViewingStatus.FOLLOW_UP),
            ViewingStatus.COMPLETED, Set.of(),
            ViewingStatus.CANCELLED, Set.of(),
            ViewingStatus.FOLLOW_UP, Set.of());

    /** canTransit 恒等于独立 oracle；requireTransit 与之一致（合法不抛、非法抛）。 */
    @Property(tries = 500)
    void transitions_matchOracle(@ForAll("states") String current, @ForAll("states") String target) {
        boolean actual = ViewingStateMachine.canTransit(current, target);
        boolean expected = ORACLE.get(current).contains(target);
        assertThat(actual)
                .as("%s → %s 的合法性应与独立规约一致", current, target)
                .isEqualTo(expected);

        if (expected) {
            // 合法转移：requireTransit 不抛
            ViewingStateMachine.requireTransit(current, target);
        } else {
            assertThatThrownBy(() -> ViewingStateMachine.requireTransit(current, target))
                    .as("非法转移 %s → %s 须抛 IllegalTransitionException", current, target)
                    .isInstanceOf(IllegalTransitionException.class);
        }
    }

    /** 终止态不可再流转到任何状态。 */
    @Property(tries = 100)
    void terminalStates_haveNoOutgoing(@ForAll("states") String target) {
        assertThat(ViewingStateMachine.canTransit(ViewingStatus.COMPLETED, target)).isFalse();
        assertThat(ViewingStateMachine.canTransit(ViewingStatus.CANCELLED, target)).isFalse();
        assertThat(ViewingStateMachine.canTransit(ViewingStatus.FOLLOW_UP, target)).isFalse();
    }

    @Provide
    Arbitrary<String> states() {
        return Arbitraries.of(ALL_STATES);
    }
}
