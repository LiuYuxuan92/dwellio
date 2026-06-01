package com.rental.platform.usercenter.wechat;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

/**
 * {@link WeChatClient} 的桩实现：从授权码确定性派生 {@code openid}，<b>不发起任何真实微信网络调用</b>。
 *
 * <p>用途与定位（需求 1.1/1.2、设计「Testing Strategy」）：</p>
 * <ul>
 *   <li>使用户中心的微信登录端点在<b>无外部依赖</b>下可端到端运行与（属性/单元/集成）测试；</li>
 *   <li>派生算法确定性：相同 {@code code} 恒得相同 {@code openid}，从而"同一用户重复登录返回同一账户"
 *       这一行为可被稳定验证（需求 1.1"创建或返回对应账户"）。</li>
 * </ul>
 *
 * <h2>失败模拟（需求 1.2）</h2>
 * <p>约定：{@code code} 为空白，或（便于测试触发失败分支）以不区分大小写的 {@code "invalid"} /
 * {@code "deny"} 开头时，抛出 {@link WeChatAuthException} 表示授权失败/拒绝授权。</p>
 *
 * <p>本桩以 {@code @ConditionalOnMissingBean} 装配：生产可提供对接真实微信 {@code code2Session} 的
 * {@link WeChatClient} Bean 覆盖之。</p>
 */
@Component
@ConditionalOnMissingBean(WeChatClient.class)
public class StubWeChatClient implements WeChatClient {

    /** 派生 openid 的前缀，便于识别其来源。 */
    public static final String OPENID_PREFIX = "wx_";

    /** 触发"授权失败/拒绝授权"的 code 前缀（仅用于桩/测试，不区分大小写）。 */
    private static final String[] INVALID_CODE_PREFIXES = {"invalid", "deny"};

    @Override
    public String exchangeOpenid(String code) {
        if (code == null || code.isBlank()) {
            throw new WeChatAuthException("微信授权码缺失，授权失败");
        }
        String normalized = code.trim();
        String lower = normalized.toLowerCase();
        for (String prefix : INVALID_CODE_PREFIXES) {
            if (lower.startsWith(prefix)) {
                throw new WeChatAuthException("微信授权失败或用户拒绝授权");
            }
        }
        return OPENID_PREFIX + sha256Hex(normalized).substring(0, 32);
    }

    /**
     * 计算入参的 SHA-256 十六进制摘要，用于确定性派生 openid。
     *
     * @param raw 原始字符串
     * @return 64 位十六进制摘要
     */
    private static String sha256Hex(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 为 JDK 标准算法，正常环境不会发生
            throw new IllegalStateException("派生 openid 失败：缺少 SHA-256 算法", e);
        }
    }
}
