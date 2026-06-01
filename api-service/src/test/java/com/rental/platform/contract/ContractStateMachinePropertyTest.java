package com.rental.platform.contract;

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
 * Property 34 的属性测试：合同签署状态推进（任务 15.2）。
 *
 * <p>Feature: house-rental-platform, Property 34: 合同签署状态推进——签署后由"待签署"转"已签署"；各方签署
 * 完成后转"已生效"并归档；生成起 7 自然日未完成签署转"已失效"且拒绝后续签署。状态机仅允许合法转移，
 * 非法转移一律拒绝。</p>
 *
 * <p><b>Validates: Requirements 20.3, 20.4, 20.5</b></p>
 *
 * <h2>测试策略</h2>
 * <p>以全部 5 个状态构成取值域，枚举 (current, target) 笛卡尔积，对照测试内独立维护的合法转移表（oracle）
 * 断言 {@link ContractStateMachine#canTransit} 与之完全一致；并断言 {@code requireTransit} 对非法转移抛
 * {@link IllegalTransitionException}。</p>
 */
// Feature: house-rental-platform, Property 34: 合同签署状态推进
class ContractStateMachinePropertyTest {

    private static final List<String> ALL_STATES = List.of(
            ContractStatus.PENDING_SIGN, ContractStatus.SIGNED, ContractStatus.EFFECTIVE,
            ContractStatus.ARCHIVED, ContractStatus.EXPIRED);

    /** 独立 oracle：合法转移表（与被测实现分别编写）。 */
    private static final Map<String, Set<String>> ORACLE = Map.of(
            ContractStatus.PENDING_SIGN, Set.of(ContractStatus.SIGNED, ContractStatus.EXPIRED),
            ContractStatus.SIGNED, Set.of(ContractStatus.EFFECTIVE, ContractStatus.EXPIRED),
            ContractStatus.EFFECTIVE, Set.of(ContractStatus.ARCHIVED),
            ContractStatus.ARCHIVED, Set.of(),
            ContractStatus.EXPIRED, Set.of());

    @Property(tries = 300)
    void transitions_matchOracle(@ForAll("states") String current, @ForAll("states") String target) {
        boolean actual = ContractStateMachine.canTransit(current, target);
        boolean expected = ORACLE.get(current).contains(target);
        assertThat(actual)
                .as("%s → %s 的合法性应与独立规约一致", current, target)
                .isEqualTo(expected);

        if (expected) {
            ContractStateMachine.requireTransit(current, target);
        } else {
            assertThatThrownBy(() -> ContractStateMachine.requireTransit(current, target))
                    .isInstanceOf(IllegalTransitionException.class);
        }
    }

    /** 终止态（已归档/已失效）无任何出边。 */
    @Property(tries = 100)
    void terminalStates_haveNoOutgoing(@ForAll("states") String target) {
        assertThat(ContractStateMachine.canTransit(ContractStatus.ARCHIVED, target)).isFalse();
        assertThat(ContractStateMachine.canTransit(ContractStatus.EXPIRED, target)).isFalse();
    }

    @Provide
    Arbitrary<String> states() {
        return Arbitraries.of(ALL_STATES);
    }
}
