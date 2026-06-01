package com.rental.platform.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;

import com.rental.platform.ledger.entity.LedgerEntry;
import com.rental.platform.ledger.mapper.LedgerEntryMapper;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Property 23 的属性测试：冲正生成相反分录且不改原分录（任务 11.6）。
 *
 * <p>Feature: house-rental-platform, Property 23: 冲正生成相反分录且不改原分录——对任意正常分录执行冲正，
 * 生成一条金额相反（方向取反、关联原分录）的冲正分录，且原分录的金额/方向/来源保持不变（仅被标记已冲正）。</p>
 *
 * <p><b>Validates: Requirements 14.5</b></p>
 *
 * <h2>测试策略</h2>
 * <p>以 {@link LedgerService} 为 SUT，{@code selectById} 返回随机 (方向, 金额) 的正常分录，捕获冲正
 * 插入的分录。断言：冲正分录方向与原相反、金额相等、{@code reversalOf} 指向原分录；原分录金额/方向/来源
 * 不变，仅 {@code reversed} 置真。</p>
 */
// Feature: house-rental-platform, Property 23: 冲正生成相反分录且不改原分录
class LedgerReversalPropertyTest {

    @Property(tries = 300)
    void reverse_generatesOpposite_andKeepsOriginUnchanged(@ForAll("normalEntries") LedgerEntry origin) {
        LedgerEntryMapper mapper = mock(LedgerEntryMapper.class);
        when(mapper.selectById(1L)).thenReturn(origin);

        // 捕获插入的冲正分录
        final LedgerEntry[] inserted = new LedgerEntry[1];
        when(mapper.insert(any(LedgerEntry.class))).thenAnswer(inv -> {
            inserted[0] = inv.getArgument(0);
            inserted[0].setId(2L);
            return 1;
        });

        String originalDirection = origin.getDirection();
        BigDecimal originalAmount = origin.getAmount();
        String originalSourceType = origin.getSourceType();
        Long originalSourceId = origin.getSourceId();

        LedgerService service = new LedgerService(mapper);
        LedgerEntry reversal = service.reverse(1L);

        // 冲正分录：方向相反、金额相等、关联原分录、类型为 REVERSAL
        assertThat(reversal.getDirection())
                .as("冲正方向须与原分录相反")
                .isNotEqualTo(originalDirection);
        assertThat(reversal.getAmount()).isEqualByComparingTo(originalAmount);
        assertThat(reversal.getReversalOf()).isEqualTo(1L);
        assertThat(reversal.getEntryKind()).isEqualTo(LedgerEntry.KIND_REVERSAL);
        assertThat(inserted[0]).isSameAs(reversal);

        // 原分录金额/方向/来源不变，仅被标记已冲正
        assertThat(origin.getDirection()).isEqualTo(originalDirection);
        assertThat(origin.getAmount()).isEqualByComparingTo(originalAmount);
        assertThat(origin.getSourceType()).isEqualTo(originalSourceType);
        assertThat(origin.getSourceId()).isEqualTo(originalSourceId);
        assertThat(origin.getReversed()).isTrue();
    }

    @Provide
    Arbitrary<LedgerEntry> normalEntries() {
        Arbitrary<String> direction = Arbitraries.of(
                LedgerEntry.DIRECTION_INCOME, LedgerEntry.DIRECTION_EXPENSE);
        Arbitrary<BigDecimal> amount = Arbitraries.bigDecimals()
                .between(new BigDecimal("0.01"), new BigDecimal("999999999.99"))
                .ofScale(2);
        Arbitrary<Long> sourceId = Arbitraries.longs().between(1L, 100000L);
        return Combinators.combine(direction, amount, sourceId).as((d, a, sid) -> {
            LedgerEntry e = new LedgerEntry();
            e.setId(1L);
            e.setSourceType("COMMISSION");
            e.setSourceId(sid);
            e.setEntryKind(LedgerEntry.KIND_NORMAL);
            e.setDirection(d);
            e.setAmount(a);
            e.setReversed(false);
            e.setReversalOf(null);
            return e;
        });
    }
}
