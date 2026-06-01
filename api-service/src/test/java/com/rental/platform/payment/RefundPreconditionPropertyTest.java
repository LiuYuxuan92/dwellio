package com.rental.platform.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;

import com.rental.platform.common.exception.BusinessException;
import com.rental.platform.payment.channel.PaymentChannelClient;
import com.rental.platform.payment.entity.PaymentTxn;
import com.rental.platform.payment.entity.RefundOrder;
import com.rental.platform.payment.mapper.PaymentTxnMapper;
import com.rental.platform.payment.mapper.RefundOrderMapper;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Property 11 的属性测试：退款单创建前置条件（任务 10.5）。
 *
 * <p>Feature: house-rental-platform, Property 11: 退款单创建前置条件——对任意 (流水状态, 是否已存在退款单)
 * 组合，PaymentService 创建退款单并置"退款处理中"当且仅当流水"已支付"且无关联退款单；否则拒绝、不建单。</p>
 *
 * <p><b>Validates: Requirements 4.4, 4.10</b></p>
 *
 * <h2>测试策略</h2>
 * <p>以 {@link PaymentService} 为 SUT，遍历流水状态 × 是否已存在退款单的组合，退款金额固定为合法值
 * （等于支付金额）。断言：当且仅当"已支付 ∧ 无退款单"时成功建单（status=REFUNDING）；其余组合抛
 * {@link BusinessException} 且不调用 insert。</p>
 */
// Feature: house-rental-platform, Property 11: 退款单创建前置条件
class RefundPreconditionPropertyTest {

    @Property(tries = 200)
    void refund_succeedsIffPaidAndNoExisting(
            @ForAll("statuses") String txnStatus,
            @ForAll boolean hasExistingRefund) {
        PaymentTxnMapper txnMapper = mock(PaymentTxnMapper.class);
        RefundOrderMapper refundMapper = mock(RefundOrderMapper.class);
        PaymentChannelClient channel = mock(PaymentChannelClient.class);
        PaymentNotifier notifier = mock(PaymentNotifier.class);

        PaymentTxn txn = new PaymentTxn();
        txn.setId(1L);
        txn.setOrderId(100L);
        txn.setAmount(new BigDecimal("5000.00"));
        txn.setStatus(txnStatus);
        when(txnMapper.selectOne(any())).thenReturn(txn);
        when(refundMapper.selectCount(any())).thenReturn(hasExistingRefund ? 1L : 0L);

        PaymentService service = new PaymentService(txnMapper, refundMapper, channel, notifier);

        boolean shouldSucceed = PaymentTxn.STATUS_PAID.equals(txnStatus) && !hasExistingRefund;
        if (shouldSucceed) {
            RefundOrder refund = service.refund(100L, new BigDecimal("5000.00"));
            assertThat(refund.getStatus()).isEqualTo(RefundOrder.STATUS_REFUNDING);
            verify(refundMapper).insert(any(RefundOrder.class));
        } else {
            try {
                service.refund(100L, new BigDecimal("5000.00"));
                org.junit.jupiter.api.Assertions.fail("应拒绝退款：status=" + txnStatus
                        + ", hasExisting=" + hasExistingRefund);
            } catch (BusinessException expected) {
                // 预期拒绝
            }
            verify(refundMapper, never()).insert(any(RefundOrder.class));
        }
    }

    @Provide
    Arbitrary<String> statuses() {
        return Arbitraries.of(PaymentTxn.STATUS_PAID, PaymentTxn.STATUS_PENDING_PAY);
    }
}
