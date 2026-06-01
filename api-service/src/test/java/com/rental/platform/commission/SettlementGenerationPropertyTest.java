package com.rental.platform.commission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import com.rental.platform.commission.entity.Commission;
import com.rental.platform.commission.entity.SettlementSheet;
import com.rental.platform.commission.mapper.CommissionMapper;
import com.rental.platform.commission.mapper.SettlementSheetMapper;
import com.rental.platform.ledger.LedgerService;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Property 26 的属性测试：结算单按经纪人唯一且金额等于明细之和（任务 12.4）。
 *
 * <p>Feature: house-rental-platform, Property 26: 结算单按经纪人唯一且金额等于明细之和——对任意待结算佣金集合，
 * 每个有待结算佣金的经纪人恰好生成一张结算单，每张结算单仅含同一经纪人的佣金，金额等于其待结算佣金之和，
 * 且每笔佣金不被纳入多张结算单。</p>
 *
 * <p><b>Validates: Requirements 16.1, 16.2, 16.5, 22.2</b></p>
 *
 * <h2>测试策略</h2>
 * <p>以 {@link CommissionService} 为 SUT，用内存列表模拟佣金表。生成任意 (经纪人, 金额) 待结算佣金集合，
 * 执行 {@code generateSettlements}。断言：生成的结算单数 = 不同经纪人数；每张单金额 = 该经纪人佣金之和；
 * 每笔佣金恰好被绑定到一张结算单（settlementId 唯一且非空）。</p>
 */
// Feature: house-rental-platform, Property 26: 结算单按经纪人唯一且金额等于明细之和
class SettlementGenerationPropertyTest {

    @Property(tries = 200)
    void eachAgentGetsOneSheet_amountEqualsSumOfItems(
            @ForAll("commissionSpecs") List<long[]> specs) {
        CommissionMapper commissionMapper = mock(CommissionMapper.class);
        SettlementSheetMapper sheetMapper = mock(SettlementSheetMapper.class);
        LedgerService ledger = mock(LedgerService.class);

        // 内存佣金表（仅待结算、未归属结算单）
        List<Commission> table = new ArrayList<>();
        long cid = 1;
        for (long[] spec : specs) {
            Commission c = new Commission();
            c.setId(cid++);
            c.setOrderId(c.getId());
            c.setAgentId(spec[0]);
            c.setAmount(BigDecimal.valueOf(spec[1]).movePointLeft(2)); // 分 → 元
            c.setStatus(CommissionStatus.PENDING_SETTLE);
            c.setSettlementId(null);
            table.add(c);
        }

        when(commissionMapper.selectList(any())).thenReturn(new ArrayList<>(table));
        AtomicLong sheetId = new AtomicLong(1);
        when(sheetMapper.insert(any(SettlementSheet.class))).thenAnswer(inv -> {
            SettlementSheet s = inv.getArgument(0);
            s.setId(sheetId.getAndIncrement());
            return 1;
        });
        // commission.updateById 回写 settlementId 到内存表
        when(commissionMapper.updateById(any(Commission.class))).thenAnswer(inv -> {
            Commission arg = inv.getArgument(0);
            for (Commission c : table) {
                if (c.getId().equals(arg.getId())) {
                    c.setSettlementId(arg.getSettlementId());
                }
            }
            return 1;
        });

        CommissionService service = new CommissionService(commissionMapper, sheetMapper, ledger);
        List<SettlementSheet> sheets = service.generateSettlements("2026-01");

        // 期望：每个不同经纪人一张单，金额 = 其佣金之和
        Map<Long, BigDecimal> expectedSumByAgent = new HashMap<>();
        for (Commission c : table) {
            expectedSumByAgent.merge(c.getAgentId(), c.getAmount(), BigDecimal::add);
        }
        assertThat(sheets).hasSize(expectedSumByAgent.size());

        Set<Long> agentsSeen = new HashSet<>();
        for (SettlementSheet sheet : sheets) {
            assertThat(agentsSeen.add(sheet.getAgentId()))
                    .as("每个经纪人至多一张结算单")
                    .isTrue();
            assertThat(sheet.getTotalAmount())
                    .as("结算单金额须等于该经纪人佣金之和")
                    .isEqualByComparingTo(expectedSumByAgent.get(sheet.getAgentId()).setScale(2, java.math.RoundingMode.HALF_UP));
        }

        // 每笔佣金恰好绑定一张结算单（settlementId 非空）
        for (Commission c : table) {
            assertThat(c.getSettlementId()).as("每笔佣金须被纳入唯一结算单").isNotNull();
        }
    }

    /** 生成 (agentId in [1..4], amountFen in [1..1_000_000]) 列表。 */
    @Provide
    Arbitrary<List<long[]>> commissionSpecs() {
        Arbitrary<Long> agentId = Arbitraries.longs().between(1L, 4L);
        Arbitrary<Long> amountFen = Arbitraries.longs().between(1L, 1_000_000L);
        Arbitrary<long[]> spec = Combinators.combine(agentId, amountFen)
                .as((a, amt) -> new long[]{a, amt});
        return spec.list().ofMinSize(1).ofMaxSize(30);
    }
}
