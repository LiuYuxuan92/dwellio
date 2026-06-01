package com.rental.platform.commission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import com.rental.platform.commission.entity.Commission;
import com.rental.platform.commission.entity.SettlementSheet;
import com.rental.platform.commission.mapper.CommissionMapper;
import com.rental.platform.commission.mapper.SettlementSheetMapper;
import com.rental.platform.ledger.LedgerService;
import com.rental.platform.ledger.entity.LedgerEntry;
import com.rental.platform.ledger.mapper.LedgerEntryMapper;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.Size;

/**
 * Property 32 的属性测试：已结算佣金分录之和等于结算单发放额之和（任务 12.7）。
 *
 * <p>Feature: house-rental-platform, Property 32: 已结算佣金分录之和等于结算单发放额之和——对任意一批已发放
 * 结算单，全部"已结算"佣金对应支出分录金额之和等于其对应结算单发放金额之和。</p>
 *
 * <p><b>Validates: Requirements 22.8</b></p>
 *
 * <h2>测试策略</h2>
 * <p>以 {@link CommissionService} 为 SUT，搭配由内存 {@link LedgerEntryMapper} 支撑的<b>真实</b>
 * {@link LedgerService}。逐张结算单执行 {@code payout}（每次发放前重新 stub 该单的佣金明细），记账写入
 * 内存总账。断言：所有已结算佣金金额之和 == 全部 (COMMISSION 来源, 支出) 分录金额之和 == 各结算单应结额之和。</p>
 */
// Feature: house-rental-platform, Property 32: 已结算佣金分录之和等于结算单发放额之和
class SettledCommissionLedgerReconciliationPropertyTest {

    @Property(tries = 100)
    void settledCommissionSum_equalsLedgerPayoutSum(
            @ForAll("settlementSizes") @Size(min = 1, max = 8) List<Integer> settlementSizes) {
        // 内存总账，由真实 LedgerService 驱动
        List<LedgerEntry> ledgerTable = new ArrayList<>();
        LedgerEntryMapper ledgerMapper = mock(LedgerEntryMapper.class);
        when(ledgerMapper.selectOne(any())).thenReturn(null); // 各结算单来源唯一，无既有分录
        when(ledgerMapper.insert(any(LedgerEntry.class))).thenAnswer(inv -> {
            LedgerEntry e = inv.getArgument(0);
            e.setId((long) (ledgerTable.size() + 1));
            ledgerTable.add(e);
            return 1;
        });
        LedgerService ledger = new LedgerService(ledgerMapper);

        CommissionMapper commissionMapper = mock(CommissionMapper.class);
        SettlementSheetMapper sheetMapper = mock(SettlementSheetMapper.class);
        when(commissionMapper.updateById(any(Commission.class))).thenReturn(1);
        when(sheetMapper.updateById(any(SettlementSheet.class))).thenReturn(1);
        CommissionService service = new CommissionService(commissionMapper, sheetMapper, ledger);

        List<Commission> settledCommissions = new ArrayList<>();
        long commissionId = 1;
        BigDecimal expectedTotal = BigDecimal.ZERO;

        for (int s = 0; s < settlementSizes.size(); s++) {
            long sheetId = s + 1;
            int itemCount = settlementSizes.get(s);
            List<Commission> items = new ArrayList<>();
            BigDecimal sheetTotal = BigDecimal.ZERO;
            for (int i = 0; i < itemCount; i++) {
                Commission c = new Commission();
                c.setId(commissionId++);
                c.setAgentId((long) (s + 1));
                c.setSettlementId(sheetId);
                c.setStatus(CommissionStatus.PENDING_SETTLE);
                c.setAmount(new BigDecimal("123.45"));
                items.add(c);
                settledCommissions.add(c);
                sheetTotal = sheetTotal.add(c.getAmount());
            }
            expectedTotal = expectedTotal.add(sheetTotal);

            SettlementSheet sheet = new SettlementSheet();
            sheet.setId(sheetId);
            sheet.setAgentId((long) (s + 1));
            sheet.setStatus(SettlementSheet.STATUS_PENDING_PAYOUT);
            sheet.setTotalAmount(sheetTotal.setScale(2, RoundingMode.HALF_UP));

            when(sheetMapper.selectById(sheetId)).thenReturn(sheet);
            // 每次发放前重新 stub：payout 内 selectList 取当前结算单的佣金明细
            when(commissionMapper.selectList(any())).thenReturn(items);

            service.payout(sheetId);
        }

        BigDecimal settledSum = BigDecimal.ZERO;
        for (Commission c : settledCommissions) {
            assertThat(c.getStatus()).isEqualTo(CommissionStatus.SETTLED);
            settledSum = settledSum.add(c.getAmount());
        }
        BigDecimal ledgerSum = BigDecimal.ZERO;
        for (LedgerEntry e : ledgerTable) {
            if (CommissionService.LEDGER_SOURCE_COMMISSION.equals(e.getSourceType())
                    && LedgerEntry.DIRECTION_EXPENSE.equals(e.getDirection())) {
                ledgerSum = ledgerSum.add(e.getAmount());
            }
        }

        assertThat(settledSum.setScale(2, RoundingMode.HALF_UP))
                .as("已结算佣金之和 == 总账发放分录之和")
                .isEqualByComparingTo(ledgerSum.setScale(2, RoundingMode.HALF_UP));
        assertThat(ledgerSum.setScale(2, RoundingMode.HALF_UP))
                .as("总账发放分录之和 == 各结算单应结额之和")
                .isEqualByComparingTo(expectedTotal.setScale(2, RoundingMode.HALF_UP));
    }

    @Provide
    Arbitrary<List<Integer>> settlementSizes() {
        return Arbitraries.integers().between(1, 6).list().ofMinSize(1).ofMaxSize(8);
    }
}
