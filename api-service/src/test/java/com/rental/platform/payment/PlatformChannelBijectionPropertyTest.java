package com.rental.platform.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.rental.platform.payment.channel.PaymentChannelClient;
import com.rental.platform.payment.entity.PaymentTxn;
import com.rental.platform.payment.mapper.PaymentTxnMapper;
import com.rental.platform.payment.mapper.RefundOrderMapper;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.Size;
import net.jqwik.api.constraints.UniqueElements;

/**
 * Property 36 的属性测试：支付流水号与渠道交易号一对一（任务 10.3）。
 *
 * <p>Feature: house-rental-platform, Property 36: 支付流水号与渠道交易号一对一——对一批交易，平台流水号与
 * 外部渠道交易号保持双射（bijection），不存在一对多或多对一。</p>
 *
 * <p><b>Validates: Requirements 19.4</b></p>
 *
 * <h2>测试策略</h2>
 * <p>每条交易生成唯一渠道号，通过 {@link PaymentService#handleCallback} 将其绑定到各自唯一的平台流水号。
 * 收集所有成功回调后形成的 (platformNo → channelNo) 映射，断言：每个平台号映射到唯一渠道号，且渠道号集合
 * 无重复（即反向也唯一）——构成双射。验签桩恒为真，每次 selectOne 返回对应待支付流水。</p>
 */
// Feature: house-rental-platform, Property 36: 支付流水号与渠道交易号一对一
class PlatformChannelBijectionPropertyTest {

    @Property(tries = 100)
    void platformAndChannelNos_formBijection(
            @ForAll("channelNoLists") @Size(min = 1, max = 30) @UniqueElements List<String> channelNos) {
        PaymentTxnMapper txnMapper = mock(PaymentTxnMapper.class);
        RefundOrderMapper refundMapper = mock(RefundOrderMapper.class);
        PaymentChannelClient channel = mock(PaymentChannelClient.class);
        PaymentNotifier notifier = mock(PaymentNotifier.class);
        when(channel.verifyCallbackSignature(anyString(), anyString())).thenReturn(true);

        PaymentService service = new PaymentService(txnMapper, refundMapper, channel, notifier);

        Map<String, String> platformToChannel = new HashMap<>();
        for (int i = 0; i < channelNos.size(); i++) {
            String platformNo = "PAY" + i;
            PaymentTxn txn = new PaymentTxn();
            txn.setId((long) i);
            txn.setPlatformNo(platformNo);
            txn.setOrderId((long) (100 + i));
            txn.setAmount(new BigDecimal("5000.00"));
            txn.setStatus(PaymentTxn.STATUS_PENDING_PAY);
            txn.setCallbackProcessed(false);
            when(txnMapper.selectOne(any())).thenReturn(txn);
            doAnswer(inv -> {
                PaymentTxn arg = inv.getArgument(0);
                platformToChannel.put(arg.getPlatformNo(), arg.getChannelNo());
                return 1;
            }).when(txnMapper).updateById(any(PaymentTxn.class));

            service.handleCallback(platformNo, channelNos.get(i), "payload" + i, "sig");
        }

        // 平台号 → 渠道号：键唯一（Map 天然保证），值集合无重复 => 双射
        Set<String> channelSet = new HashSet<>(platformToChannel.values());
        assertThat(platformToChannel.keySet())
                .as("每个平台流水号应映射唯一渠道号")
                .hasSize(channelNos.size());
        assertThat(channelSet)
                .as("渠道号集合无重复（反向唯一），与平台号构成双射")
                .hasSize(channelNos.size());
        assertThat(channelSet).containsExactlyInAnyOrderElementsOf(channelNos);
    }

    @Provide
    Arbitrary<List<String>> channelNoLists() {
        Arbitrary<String> channelNo = Arbitraries.integers().between(1, 100000)
                .map(n -> "CH" + n);
        return channelNo.list().ofMinSize(1).ofMaxSize(30).uniqueElements();
    }
}
