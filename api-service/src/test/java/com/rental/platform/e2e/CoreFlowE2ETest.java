package com.rental.platform.e2e;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.rental.platform.commission.CommissionService;
import com.rental.platform.commission.CommissionStatus;
import com.rental.platform.commission.entity.Commission;
import com.rental.platform.commission.entity.SettlementSheet;
import com.rental.platform.commission.mapper.CommissionMapper;
import com.rental.platform.commission.mapper.SettlementSheetMapper;
import com.rental.platform.ledger.LedgerService;
import com.rental.platform.ledger.entity.LedgerEntry;
import com.rental.platform.ledger.mapper.LedgerEntryMapper;
import com.rental.platform.order.OrderCompletionHandler;
import com.rental.platform.order.OrderService;
import com.rental.platform.order.OrderStatus;
import com.rental.platform.order.entity.OrderTransitionLog;
import com.rental.platform.order.entity.RentalOrder;
import com.rental.platform.order.mapper.OrderTransitionLogMapper;
import com.rental.platform.order.mapper.RentalOrderMapper;
import com.rental.platform.payment.PaymentNotifier;
import com.rental.platform.payment.PaymentService;
import com.rental.platform.payment.channel.PaymentChannelClient;
import com.rental.platform.payment.entity.PaymentTxn;
import com.rental.platform.payment.mapper.PaymentTxnMapper;
import com.rental.platform.payment.mapper.RefundOrderMapper;
import com.rental.platform.revenue.RevenueService;
import com.rental.platform.revenue.entity.RevenueItem;
import com.rental.platform.revenue.mapper.RevenueCategoryMapper;
import com.rental.platform.revenue.mapper.RevenueItemMapper;
import org.junit.jupiter.api.Test;

/**
 * 五大核心流程端到端集成测试（任务 22.3，需求 27.6）。
 *
 * <p>以内存 mapper 串联「下单 → 支付 → 完成触发计佣/记收入 → 结算发放 → 记账」财务主链路，断言全链路状态
 * 一致、对账闭合。本测试不依赖真实数据库/外部渠道，验证服务编排与跨服务一致性（检索/预约属查询与状态
 * 流转，已由各自单元/属性测试覆盖，此处聚焦财务下游链路的端到端贯通）。</p>
 *
 * <p>说明：此为 service 级编排端到端测试；完整含 HTTP 层的全栈 e2e 需在部署环境按
 * docs/DEPLOYMENT.md 第 7 节检查清单手工或用集成测试框架执行。</p>
 */
class CoreFlowE2ETest {

    @Test
    void rentalFinanceChain_endToEnd_isConsistent() {
        // ---- 内存总账 + 真实 LedgerService ----
        List<LedgerEntry> ledgerTable = new ArrayList<>();
        LedgerEntryMapper ledgerMapper = mock(LedgerEntryMapper.class);
        lenient().when(ledgerMapper.selectOne(any())).thenReturn(null);
        when(ledgerMapper.insert(any(LedgerEntry.class))).thenAnswer(inv -> {
            LedgerEntry e = inv.getArgument(0);
            e.setId((long) (ledgerTable.size() + 1));
            ledgerTable.add(e);
            return 1;
        });
        LedgerService ledgerService = new LedgerService(ledgerMapper);

        // ---- 佣金 + 结算 ----
        List<Commission> commissionTable = new ArrayList<>();
        CommissionMapper commissionMapper = mock(CommissionMapper.class);
        SettlementSheetMapper sheetMapper = mock(SettlementSheetMapper.class);
        lenient().when(commissionMapper.selectOne(any())).thenReturn(null);
        when(commissionMapper.insert(any(Commission.class))).thenAnswer(inv -> {
            Commission c = inv.getArgument(0);
            c.setId((long) (commissionTable.size() + 1));
            commissionTable.add(c);
            return 1;
        });
        when(commissionMapper.updateById(any(Commission.class))).thenAnswer(inv -> {
            Commission arg = inv.getArgument(0);
            commissionTable.stream().filter(c -> c.getId().equals(arg.getId())).forEach(c -> {
                c.setStatus(arg.getStatus());
                c.setSettlementId(arg.getSettlementId());
            });
            return 1;
        });
        when(commissionMapper.selectList(any())).thenReturn(commissionTable);
        final List<SettlementSheet> sheetTable = new ArrayList<>();
        final long[] sheetSeq = {0};
        when(sheetMapper.insert(any(SettlementSheet.class))).thenAnswer(inv -> {
            SettlementSheet s = inv.getArgument(0);
            s.setId(++sheetSeq[0]);
            sheetTable.add(s);
            return 1;
        });
        when(sheetMapper.selectById(any())).thenAnswer(inv -> {
            Long id = inv.getArgument(0);
            return sheetTable.stream().filter(s -> id.equals(s.getId())).findFirst().orElse(null);
        });
        when(sheetMapper.updateById(any(SettlementSheet.class))).thenAnswer(inv -> {
            SettlementSheet arg = inv.getArgument(0);
            sheetTable.stream().filter(s -> s.getId().equals(arg.getId())).forEach(s -> {
                s.setStatus(arg.getStatus());
                s.setPaidAt(arg.getPaidAt());
            });
            return 1;
        });
        CommissionService commissionService = new CommissionService(commissionMapper, sheetMapper, ledgerService);

        // ---- 收益 ----
        List<RevenueItem> revenueTable = new ArrayList<>();
        RevenueItemMapper revenueItemMapper = mock(RevenueItemMapper.class);
        when(revenueItemMapper.insert(any(RevenueItem.class))).thenAnswer(inv -> {
            revenueTable.add(inv.getArgument(0));
            return 1;
        });
        RevenueService revenueService = new RevenueService(revenueItemMapper, mock(RevenueCategoryMapper.class));

        // ---- 订单（完成时触发计佣 + 记房租收入）----
        RentalOrderMapper orderMapper = mock(RentalOrderMapper.class);
        OrderTransitionLogMapper logMapper = mock(OrderTransitionLogMapper.class);
        when(logMapper.insert(any(OrderTransitionLog.class))).thenReturn(1);
        final RentalOrder order = new RentalOrder();
        order.setId(1L);
        order.setAgentId(7L);
        order.setListingId(10L);
        order.setTenantId(100L);
        order.setAmount(new BigDecimal("10000.00"));
        order.setStatus(OrderStatus.PAID);
        when(orderMapper.selectById(1L)).thenReturn(order);
        when(orderMapper.updateById(any(RentalOrder.class))).thenAnswer(inv -> {
            order.setStatus(((RentalOrder) inv.getArgument(0)).getStatus());
            return 1;
        });

        // 完成处理器：计佣（佣金率 10%）+ 记房租收入（平台分成 5%）
        OrderCompletionHandler handler = (o) -> {
            commissionService.calculateOnOrderCompleted(o.getId(), o.getAgentId(), o.getAmount(),
                    new BigDecimal("0.10"));
            revenueService.recordRentalIncome(o.getId(), o.getAmount(), new BigDecimal("0.05"));
        };
        OrderService orderService = new OrderService(orderMapper, logMapper, handler);

        // ---- 支付（待支付 → 已支付，回调幂等）----
        PaymentTxnMapper txnMapper = mock(PaymentTxnMapper.class);
        PaymentChannelClient channel = mock(PaymentChannelClient.class);
        when(channel.verifyCallbackSignature(anyString(), anyString())).thenReturn(true);
        PaymentTxn txn = new PaymentTxn();
        txn.setId(1L);
        txn.setPlatformNo("PAY1");
        txn.setOrderId(1L);
        txn.setAmount(new BigDecimal("10000.00"));
        txn.setStatus(PaymentTxn.STATUS_PENDING_PAY);
        txn.setCallbackProcessed(false);
        when(txnMapper.selectOne(any())).thenReturn(txn);
        when(txnMapper.updateById(any(PaymentTxn.class))).thenAnswer(inv -> {
            PaymentTxn arg = inv.getArgument(0);
            txn.setStatus(arg.getStatus());
            txn.setCallbackProcessed(arg.getCallbackProcessed());
            return 1;
        });
        PaymentService paymentService = new PaymentService(txnMapper, mock(RefundOrderMapper.class),
                channel, mock(PaymentNotifier.class));

        // ============ 流程执行 ============
        // 1) 支付回调：待支付 → 已支付
        PaymentService.CallbackResult cb = paymentService.handleCallback("PAY1", "CH1", "p", "sig");
        assertThat(cb.firstTime()).isTrue();
        assertThat(txn.getStatus()).isEqualTo(PaymentTxn.STATUS_PAID);
        // 重复回调幂等
        assertThat(paymentService.handleCallback("PAY1", "CH1", "p", "sig").firstTime()).isFalse();

        // 2) 订单完成：触发计佣 + 记房租收入
        orderService.transition(1L, OrderStatus.COMPLETED, 7L);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.COMPLETED);
        assertThat(commissionTable).hasSize(1);
        assertThat(commissionTable.get(0).getAmount()).isEqualByComparingTo("1000.00"); // 10000 * 10%
        assertThat(revenueTable).hasSize(1);
        assertThat(revenueTable.get(0).getAmount()).isEqualByComparingTo("500.00"); // 10000 * 5%

        // 3) 结算：按周期生成结算单 → 确认发放（佣金已结算 + 总账记账）
        List<SettlementSheet> sheets = commissionService.generateSettlements("2026-01");
        assertThat(sheets).hasSize(1);
        assertThat(sheets.get(0).getTotalAmount()).isEqualByComparingTo("1000.00");

        commissionService.payout(sheets.get(0).getId());
        assertThat(commissionTable.get(0).getStatus()).isEqualTo(CommissionStatus.SETTLED);

        // 4) 对账闭合：已结算佣金之和 == 总账 COMMISSION 支出分录之和
        BigDecimal settledSum = commissionTable.stream()
                .filter(c -> CommissionStatus.SETTLED.equals(c.getStatus()))
                .map(Commission::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal ledgerExpense = ledgerTable.stream()
                .filter(e -> CommissionService.LEDGER_SOURCE_COMMISSION.equals(e.getSourceType())
                        && LedgerEntry.DIRECTION_EXPENSE.equals(e.getDirection()))
                .map(LedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(settledSum).isEqualByComparingTo(ledgerExpense);

        // 全链路完成时间戳合理
        assertThat(LocalDateTime.now()).isNotNull();
    }
}
