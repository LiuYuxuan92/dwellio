package com.rental.platform.auth;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JWT 会话令牌配置（绑定前缀 {@code platform.security.jwt}）。
 *
 * <p>对应需求 26.1/26.2（令牌签名与有效期校验）与 1.1（承租人登录签发 7 天令牌）。
 * 全部配置项支持通过环境变量覆盖（见 {@code application.yml} 占位符），便于生产部署注入独立密钥。</p>
 */
@ConfigurationProperties(prefix = "platform.security.jwt")
public class JwtProperties {

    /**
     * 签名密钥（HS256）。经 SHA-256 派生为 256 位密钥，故配置值可为任意长度口令。
     *
     * <p><b>生产环境必须通过环境变量 {@code PLATFORM_JWT_SECRET} 注入独立密钥；</b>
     * 默认值仅供本地开发/测试，严禁用于生产。</p>
     */
    private String secret = JwtService.DEV_DEFAULT_SECRET;

    /** 签发方标识（写入 {@code iss} 声明）。 */
    private String issuer = "rental-platform";

    /** 承租人令牌默认有效期（需求 1.1：7 天）。 */
    private Duration tenantTtl = Duration.ofDays(7);

    /** 后台用户（运营/财务/超管）令牌默认有效期。 */
    private Duration adminTtl = Duration.ofHours(8);

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }

    public String getIssuer() {
        return issuer;
    }

    public void setIssuer(String issuer) {
        this.issuer = issuer;
    }

    public Duration getTenantTtl() {
        return tenantTtl;
    }

    public void setTenantTtl(Duration tenantTtl) {
        this.tenantTtl = tenantTtl;
    }

    public Duration getAdminTtl() {
        return adminTtl;
    }

    public void setAdminTtl(Duration adminTtl) {
        this.adminTtl = adminTtl;
    }
}
