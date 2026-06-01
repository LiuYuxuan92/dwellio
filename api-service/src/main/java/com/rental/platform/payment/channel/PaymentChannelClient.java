package com.rental.platform.payment.channel;

/**
 * 支付渠道客户端抽象（需求 4.1/4.2/19.2）。
 *
 * <p>将与外部支付渠道（如微信支付）的交互抽象化，使支付服务可在无外部网络/无真实渠道凭证下完整运行
 * 与测试。默认提供 {@link StubPaymentChannelClient} 桩实现；生产可提供对接真实渠道的实现覆盖之。</p>
 */
public interface PaymentChannelClient {

    /**
     * 为指定平台流水号生成预支付参数（供客户端调起支付，需求 4.1）。
     *
     * @param platformNo 平台支付流水号
     * @param amountFen  支付金额（分）
     * @return 预支付参数串（如 prepay_id 或调起参数 JSON）
     */
    String createPrepay(String platformNo, long amountFen);

    /**
     * 校验渠道回调签名（需求 4.3/19.3）。
     *
     * @param payload   回调报文
     * @param signature 回调签名
     * @return 验签通过返回 {@code true}
     */
    boolean verifyCallbackSignature(String payload, String signature);
}
