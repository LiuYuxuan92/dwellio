package com.rental.platform.commission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import com.rental.platform.commission.entity.Commission;
import com.rental.platform.commission.entity.SettlementSheet;
import com.rental.platform.commission.mapper.CommissionMapper;
import com.rental.platform.commission.mapper.SettlementSheetMapper;
import com.rental.platform.ledger.LedgerService;
import com.rental.platform.ledger.entity.LedgerEntry;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

/**
 * Property 27 的属性测试：发放成功批量结算与失败原子回滚（任务 12.6）。
 *
 * <p>Feature: house-rental-platform, Property 27: 发放成功批量结算与失败原子回滚——发放成功时结算单内全部佣金
 * 置"已结算"且结算单置"已发放"；记账/支付失败时整体回滚至发放前状态，无佣金被置"已结算"。</p>
 *
 * <p><b>Validates: Requirements 16.3, 16.4, 22.4, 22.5</b></p>
 *
 * <h2>测试策略</h2>
 * <p>以 {@link CommissionService} 为 SUT，结算单含 N 笔"待结算"佣金。两种情形：</p>
 * <ul>
 *   <li><b>记账成功</b>：断言全部佣金被写为"已结算"、结算单"已发放"、记账被调用且金额 = 应结额；</li>
 *   <li><b>记账失败</b>（LedgerService 抛异常）：断言 {@code payout} 向上抛异常——由此 {@code @Transactional}
 *       回滚全部更新（生产语义）；本单元层面通过异常传播 + 未提交来体现原子性（不吞异常即保证回滚触发）。</li>
 * </ul>
 */
// Feature: house-rental-platform, Property 27: 发放成功批量结算与失败原子回滚
class PayoutAtomicityPropertyTest {

    @Property(tries = 150)
    void payout_success_settlesAll_andRecordsLedger(@ForAll @IntRange(min = 1, max = 10) int n) {
        Fixture f = fixture(n);
        when(f.ledger.record(anyString(), any(), any(), anyString())).thenReturn(new LedgerEntry());

        SettlementSheet result = f.service.payout(1L);

        assertThat(result.getStatus()).isEqualTo(SettlementSheet.STATUS_PAID_OUT);
        // 全部佣金被置"已结算"
        for (Commission c : f.commissions) {
            assertThat(c.getStatus()).isEqualTo(CommissionStatus.SETTLED);
        }
        // 记账金额 = 应结额，方向为支出
        f.verifyLedgerRecorded();
    }

    @Property(tries = 150)
    void payout_ledgerFailure_propagates_forRollback(@ForAll @IntRange(min = 1, max = 10) int n) {
        Fixture f = fixture(n);
        doThrow(new RuntimeException("记账失败")).when(f.ledger)
                .record(anyString(), any(), any(), anyString());

        // 记账失败须向上抛异常，触发 @Transactional 回滚（不得吞异常静默提交）
        assertThatThrownBy(() -> f.service.payout(1L))
                .as("记账失败须抛异常以触发事务回滚")
                .isInstanceOf(RuntimeException.class);
    }

    // -----------------------------------------------------------------
    // Fixture
    // -----------------------------------------------------------------

    private static final class Fixture {
        CommissionMapper commissionMapper;
        SettlementSheetMapper sheetMapper;
        LedgerService ledger;
        CommissionService service;
        SettlementSheet sheet;
        List<Commission> commissions;

        void verifyLedgerRecorded() {
            org.mockito.Mockito.verify(ledger).record(
                    eq(CommissionService.LEDGER_SOURCE_COMMISSION),
                    eq(sheet.getId()),
                    eq(sheet.getTotalAmount()),
                    eq(LedgerEntry.DIRECTION_EXPENSE));
        }
    }

    private Fixture fixture(int n) {
        Fixture f = new Fixture();
        f.commissionMapper = mock(CommissionMapper.class);
        f.sheetMapper = mock(SettlementSheetMapper.class);
        f.ledger = mock(LedgerService.class);

        f.commissions = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (int i = 0; i < n; i++) {
            Commission c = new Commission();
            c.setId((long) (i + 1));
            c.setAgentId(7L);
            c.setSettlementId(1L);
            c.setStatus(CommissionStatus.PENDING_SETTLE);
            c.setAmount(new BigDecimal("100.00"));
            total = total.add(c.getAmount());
            f.commissions.add(c);
        }

        f.sheet = new SettlementSheet();
        f.sheet.setId(1L);
        f.sheet.setAgentId(7L);
        f.sheet.setStatus(SettlementSheet.STATUS_PENDING_PAYOUT);
        f.sheet.setTotalAmount(total.setScale(2, java.math.RoundingMode.HALF_UP));

        when(f.sheetMapper.selectById(1L)).thenReturn(f.sheet);
        when(f.commissionMapper.selectList(any())).thenReturn(f.commissions);
        when(f.commissionMapper.updateById(any(Commission.class))).thenReturn(1);
        when(f.sheetMapper.updateById(any(SettlementSheet.class))).thenAnswer(inv -> {
            SettlementSheet arg = inv.getArgument(0);
            f.sheet.setStatus(arg.getStatus());
            return 1;
        });

        f.service = new CommissionService(f.commissionMapper, f.sheetMapper, f.ledger);
        return f;
    }
}
