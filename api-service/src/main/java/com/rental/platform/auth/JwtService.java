package com.rental.platform.auth;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.Objects;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.rental.platform.common.config.PlatformTimeConfig;
import com.rental.platform.common.exception.UnauthorizedException;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * JWT 会话令牌签发与校验服务。
 *
 * <p>对应需求：</p>
 * <ul>
 *   <li>26.1：携带令牌请求受保护接口时，1 秒内完成签名与有效期校验并放行；</li>
 *   <li>26.2：令牌缺失/签名无效/已过期 → 拒绝并返回 401（本服务以抛出
 *       {@link UnauthorizedException} 表达，由全局异常处理器映射为 401）；</li>
 *   <li>1.1：承租人登录签发有效期 7 天的会话令牌（由 {@link JwtProperties#getTenantTtl()} 配置）。</li>
 * </ul>
 *
 * <h2>算法与密钥</h2>
 * <p>采用 <b>HS256</b> 对称签名。配置密钥（{@code platform.security.jwt.secret}）经 SHA-256 派生为
 * 256 位密钥（HS256 要求密钥 ≥ 256 位），因此配置值可为任意长度口令，便于环境变量覆盖。</p>
 *
 * <h2>性能（需求 26.1）</h2>
 * <p>签名与校验均为本地对称加密运算，单次耗时在微秒级，远低于 1 秒上限；无网络/IO 依赖。</p>
 *
 * <h2>可测试性（任务 3.5 / Property 40）</h2>
 * <p>注入 {@link Clock} 作为时间源：{@link #issue} 以时钟当前时刻为签发时间，{@link #parse} 以
 * 时钟当前时刻判定是否过期。测试可注入固定/可推进时钟，对"签名有效且未过期才放行"做确定性断言。</p>
 *
 * <h2>线程安全</h2>
 * <p>不持有可变状态（{@link SecretKey} 不可变，{@link Clock} 线程安全），可作为单例安全使用。</p>
 */
@Service
public class JwtService {

    /**
     * 开发/测试默认签名密钥（占位）。
     *
     * <p><b>警告：仅用于本地开发与单元/属性测试，生产环境必须通过
     * {@code platform.security.jwt.secret}（环境变量 {@code PLATFORM_JWT_SECRET}）覆盖。</b></p>
     */
    public static final String DEV_DEFAULT_SECRET = "dev-only-insecure-jwt-secret-change-me";

    /** 主体类型声明键：标识令牌所属主体类型（tenant/agent/admin）。 */
    public static final String CLAIM_SUBJECT_TYPE = "stype";

    private final SecretKey signingKey;
    private final String issuer;
    private final Duration tenantTtl;
    private final Duration adminTtl;
    private final Clock clock;

    /**
     * 生产构造器：由 Spring 注入配置并使用平台统一时区系统时钟。
     *
     * @param properties JWT 配置
     */
    public JwtService(JwtProperties properties) {
        this(properties, Clock.system(PlatformTimeConfig.ZONE));
    }

    /**
     * 全参构造器（测试可注入固定时钟）。
     *
     * @param properties JWT 配置
     * @param clock      时间源
     */
    public JwtService(JwtProperties properties, Clock clock) {
        Objects.requireNonNull(properties, "JwtProperties 不能为空");
        this.signingKey = deriveKey(properties.getSecret());
        this.issuer = properties.getIssuer();
        this.tenantTtl = properties.getTenantTtl();
        this.adminTtl = properties.getAdminTtl();
        this.clock = Objects.requireNonNull(clock, "clock 不能为空");
    }

    /**
     * 便于在无 Spring 容器的测试中以原始密钥串与固定时钟构造。
     *
     * @param secret    签名密钥串
     * @param issuer    签发方
     * @param tenantTtl 承租人令牌有效期
     * @param adminTtl  后台用户令牌有效期
     * @param clock     时间源
     */
    public JwtService(String secret, String issuer, Duration tenantTtl, Duration adminTtl, Clock clock) {
        this.signingKey = deriveKey(secret);
        this.issuer = issuer;
        this.tenantTtl = Objects.requireNonNull(tenantTtl, "tenantTtl 不能为空");
        this.adminTtl = Objects.requireNonNull(adminTtl, "adminTtl 不能为空");
        this.clock = Objects.requireNonNull(clock, "clock 不能为空");
    }

    /**
     * 为承租人签发会话令牌（需求 1.1：默认 7 天有效期）。
     *
     * @param tenantId 承租人账户 ID，不能为空
     * @return 已签名的 JWT 字符串
     */
    public String issueTenantToken(Long tenantId) {
        Objects.requireNonNull(tenantId, "tenantId 不能为空");
        return issue(String.valueOf(tenantId), Map.of(CLAIM_SUBJECT_TYPE, "tenant"), tenantTtl);
    }

    /**
     * 为后台用户签发会话令牌。
     *
     * @param adminUserId 后台用户 ID，不能为空
     * @return 已签名的 JWT 字符串
     */
    public String issueAdminToken(Long adminUserId) {
        Objects.requireNonNull(adminUserId, "adminUserId 不能为空");
        return issue(String.valueOf(adminUserId), Map.of(CLAIM_SUBJECT_TYPE, "admin"), adminTtl);
    }

    /**
     * 通用签发：以给定主体、自定义声明与有效期签发一枚 HS256 令牌。
     *
     * <p>签发时间（{@code iat}）取时钟当前时刻（截断到秒），过期时间（{@code exp}）为
     * {@code iat + ttl}。{@code iss} 取配置签发方。</p>
     *
     * @param subject 主体标识（如用户 ID），不能为空白
     * @param claims  自定义声明（可为空/{@code null}）；保留声明（sub/iat/exp/iss）会被覆盖
     * @param ttl     有效期，必须为正
     * @return 已签名的 JWT 字符串
     * @throws IllegalArgumentException 当主体为空白或 ttl 非正时
     */
    public String issue(String subject, Map<String, ?> claims, Duration ttl) {
        if (subject == null || subject.isBlank()) {
            throw new IllegalArgumentException("subject 不能为空");
        }
        if (ttl == null || ttl.isNegative() || ttl.isZero()) {
            throw new IllegalArgumentException("ttl 必须为正");
        }
        // 截断到秒：JWT 的 iat/exp 以秒为单位，避免毫秒部分在校验时引入边界歧义
        Instant issuedAt = clock.instant().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        Instant expiration = issuedAt.plus(ttl);

        var builder = Jwts.builder()
                .issuer(issuer)
                .subject(subject)
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expiration));

        if (claims != null) {
            for (Map.Entry<String, ?> entry : claims.entrySet()) {
                builder.claim(entry.getKey(), entry.getValue());
            }
        }
        return builder.signWith(signingKey).compact();
    }

    /**
     * 校验并解析令牌，校验通过返回声明集合（需求 26.1）。
     *
     * <p>校验内容：签名有效性 + 是否过期（以时钟当前时刻为基准）。任一不满足均抛出
     * {@link UnauthorizedException}（缺失令牌、签名无效、已过期、格式非法统一映射 401，需求 26.2）。</p>
     *
     * @param token JWT 字符串
     * @return 解析得到的声明集合
     * @throws UnauthorizedException 当令牌缺失、签名无效、已过期或格式非法时
     */
    public Claims parse(String token) {
        if (token == null || token.isBlank()) {
            throw new UnauthorizedException("会话令牌缺失");
        }
        try {
            return Jwts.parser()
                    .verifyWith(signingKey)
                    .requireIssuer(issuer)
                    // 以可控时钟判定过期，便于测试；生产为系统时钟
                    .clock(() -> Date.from(clock.instant()))
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (ExpiredJwtException e) {
            throw new UnauthorizedException("会话令牌已过期");
        } catch (JwtException | IllegalArgumentException e) {
            // 签名无效、格式非法、issuer 不符等
            throw new UnauthorizedException("会话令牌无效");
        }
    }

    /**
     * 校验令牌是否有效（签名有效且未过期），不抛异常。
     *
     * @param token JWT 字符串
     * @return 有效返回 {@code true}，否则 {@code false}
     */
    public boolean isValid(String token) {
        try {
            parse(token);
            return true;
        } catch (UnauthorizedException e) {
            return false;
        }
    }

    /**
     * 解析并返回令牌主体（{@code sub}）。
     *
     * @param token JWT 字符串
     * @return 主体标识
     * @throws UnauthorizedException 当令牌无效时
     */
    public String getSubject(String token) {
        return parse(token).getSubject();
    }

    /**
     * 将配置密钥串经 SHA-256 派生为 256 位 HMAC-SHA 密钥。
     *
     * @param secret 配置密钥串，不能为空白
     * @return HS256 签名密钥
     */
    private static SecretKey deriveKey(String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalArgumentException("JWT 签名密钥（platform.security.jwt.secret）不能为空");
        }
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            byte[] keyBytes = sha256.digest(secret.getBytes(StandardCharsets.UTF_8));
            return Keys.hmacShaKeyFor(keyBytes);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("初始化 JWT 签名密钥失败：缺少 SHA-256 算法", e);
        }
    }
}
