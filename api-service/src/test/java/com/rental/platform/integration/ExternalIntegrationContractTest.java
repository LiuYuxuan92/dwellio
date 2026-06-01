package com.rental.platform.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rental.platform.contract.esign.EContractClient;
import com.rental.platform.contract.esign.StubEContractClient;
import com.rental.platform.payment.channel.PaymentChannelClient;
import com.rental.platform.payment.channel.StubPaymentChannelClient;
import com.rental.platform.usercenter.wechat.StubWeChatClient;
import com.rental.platform.usercenter.wechat.WeChatAuthException;
import com.rental.platform.usercenter.wechat.WeChatClient;
import org.junit.jupiter.api.Test;

/**
 * 外部集成代表性集成测试（任务 22.4）。
 *
 * <p>以 stub 实现验证微信登录、支付渠道（预支付/回调验签）、电子签章合同生成的调用契约（需求 1.1/4.1/4.8/20.1）。
 * 真实渠道由生产环境提供同名 Bean 覆盖，这里验证桩在无外部依赖下的契约稳定性与失败语义。</p>
 *
 * <p>Validates: Requirements 1.1, 4.1, 4.8, 20.1, 25.2</p>
 */
class ExternalIntegrationContractTest {

    @Test
    void wechatLogin_validCode_returnsStableOpenid() {
        WeChatClient client = new StubWeChatClient();
        String openid1 = client.exchangeOpenid("code-abc");
        String openid2 = client.exchangeOpenid("code-abc");
        // 同一 code 确定性映射到同一 openid（支撑"重复登录返回同一账户"）
        assertThat(openid1).isEqualTo(openid2).startsWith(StubWeChatClient.OPENID_PREFIX);
    }

    @Test
    void wechatLogin_invalidCode_throwsAuthException() {
        WeChatClient client = new StubWeChatClient();
        assertThatThrownBy(() -> client.exchangeOpenid("invalid-xxx"))
                .isInstanceOf(WeChatAuthException.class);
        assertThatThrownBy(() -> client.exchangeOpenid(" "))
                .isInstanceOf(WeChatAuthException.class);
    }

    @Test
    void paymentChannel_prepayAndSignatureContract() {
        PaymentChannelClient channel = new StubPaymentChannelClient();
        String prepay = channel.createPrepay("PAY1", 500000L);
        assertThat(prepay).contains("PAY1");
        // 验签契约：sig-<payload> 视为有效，其余无效
        assertThat(channel.verifyCallbackSignature("payload", "sig-payload")).isTrue();
        assertThat(channel.verifyCallbackSignature("payload", "wrong")).isFalse();
        assertThat(channel.verifyCallbackSignature("payload", null)).isFalse();
    }

    @Test
    void econtract_generateFile_returnsUrl() {
        EContractClient client = new StubEContractClient();
        String url = client.generateContractFile(1L, "tpl-1");
        assertThat(url).contains("tpl-1").contains("1");
    }
}
