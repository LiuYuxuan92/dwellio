package com.rental.platform.payment.channel;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

/**
 * {@link PaymentChannelClient} 的桩实现：确定性生成预支付参数、按约定规则验签，<b>不发起真实渠道调用</b>。
 *
 * <p>用途（需求 4.1/4.3、设计「Testing Strategy」）：使支付端点在无外部依赖下可端到端运行与测试。
 * 验签约定：签名等于 {@code "sig-" + payload} 视为有效（便于测试构造有效/无效回调）。
 * 以 {@code @ConditionalOnMissingBean} 装配，生产可提供对接真实渠道的实现覆盖之。</p>
 */
@Component
@ConditionalOnMissingBean(PaymentChannelClient.class)
public class StubPaymentChannelClient implements PaymentChannelClient {

    /** 桩验签前缀：有效签名约定为 {@code "sig-" + payload}。 */
    public static final String SIGNATURE_PREFIX = "sig-";

    @Override
    public String createPrepay(String platformNo, long amountFen) {
        // 确定性派生预支付参数，不发起真实网络调用
        return "prepay_" + platformNo + "_" + amountFen;
    }

    @Override
    public boolean verifyCallbackSignature(String payload, String signature) {
        if (payload == null || signature == null) {
            return false;
        }
        return signature.equals(SIGNATURE_PREFIX + payload);
    }
}
