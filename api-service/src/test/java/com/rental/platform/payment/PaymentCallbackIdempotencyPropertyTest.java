package com.rental.platform.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atMost;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;

import com.rental.platform.payment.channel.PaymentChannelClient;
import com.rental.platform.payment.entity.PaymentTxn;
import com.rental.platform.payment.mapper.PaymentTxnMapper;
import com.rental.platform.payment.mapper.RefundOrderMapper;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

/**
 * Property 10 的属性测试：支付回调状态转移与幂等（任务 10.2）。
 *
 * <p>Feature: house-rental-platform, Property 10: 支付回调状态转移与幂等——对任意重复回调序列，首个成功回调
 * 将"待支付"流水更新为"已支付"并触发一次通知；后续重复回调不变更状态、不重复通知、仅处理一次。</p>
 *
 * <p><b>Validates: Requirements 4.2, 4.9, 19.5</b></p>
 *
 * <h2>测试策略</h2>
 * <p>以 {@link PaymentService} 为 SUT，模拟一条"待支付"流水，连续投递 N（1–10）次相同成功回调。
 * {@code callbackProcessed} 幂等标记由首个回调置真后回写，后续回调命中幂等分支。断言：最终状态为"已支付"，
 * 通知恰好触发一次（无论 N 多大），状态变更（updateById）至多发生一次。</p>
 */
// Feature: house-rental-platform, Property 10: 支付回调状态转移与幂等
class PaymentCallbackIdempotencyPropertyTest {

    @Property(tries = 200)
    void repeatedCallbacks_processOnce_notifyOnce(@ForAll @IntRange(min = 1, max = 10) int repeats) {
        PaymentTxnMapper txnMapper = mock(PaymentTxnMapper.class);
        RefundOrderMapper refundMapper = mock(RefundOrderMapper.class);
        PaymentChannelClient channel = mock(PaymentChannelClient.class);
        PaymentNotifier notifier = mock(PaymentNotifier.class);

        PaymentTxn txn = new PaymentTxn();
        txn.setId(1L);
        txn.setPlatformNo("PAY1");
        txn.setOrderId(100L);
        txn.setAmount(new BigDecimal("5000.00"));
        txn.setStatus(PaymentTxn.STATUS_PENDING_PAY);
        txn.setCallbackProcessed(false);

        when(channel.verifyCallbackSignature(anyString(), anyString())).thenReturn(true);
        when(txnMapper.selectOne(any())).thenReturn(txn);
        // 回写：模拟首个回调将状态与幂等标记持久化，后续 selectOne 取到已处理流水
        doAnswer(inv -> {
            PaymentTxn arg = inv.getArgument(0);
            txn.setStatus(arg.getStatus());
            txn.setCallbackProcessed(arg.getCallbackProcessed());
            txn.setChannelNo(arg.getChannelNo());
            return 1;
        }).when(txnMapper).updateById(any(PaymentTxn.class));

        PaymentService service = new PaymentService(txnMapper, refundMapper, channel, notifier);

        int firstTimeCount = 0;
        for (int i = 0; i < repeats; i++) {
            PaymentService.CallbackResult r = service.handleCallback("PAY1", "CH1", "payload", "sig");
            if (r.firstTime()) {
                firstTimeCount++;
            }
        }

        assertThat(txn.getStatus())
                .as("最终状态须为已支付")
                .isEqualTo(PaymentTxn.STATUS_PAID);
        assertThat(firstTimeCount)
                .as("无论回调多少次，仅有一次被标记为首次处理")
                .isEqualTo(1);
        // 仅首个回调触发通知与状态变更
        verify(notifier, times(1)).notifyPaid(anyLong(), anyString());
        verify(txnMapper, atMost(1)).updateById(any(PaymentTxn.class));
    }
}
