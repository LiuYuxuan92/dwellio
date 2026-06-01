package com.rental.platform.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import com.rental.platform.common.exception.UnauthorizedException;

import io.jsonwebtoken.Claims;

/**
 * {@link JwtService} 的示例与边界单元测试。
 *
 * <p>覆盖需求 26.1（签名 + 有效期校验放行）、26.2（缺失/无效/过期 → 401，本服务以
 * {@link UnauthorizedException} 表达）、1.1（承租人 7 天令牌）。性能上令牌校验为本地对称加密，
 * 单次远低于 1 秒上限（需求 26.1），此处一并以一个简单计时断言佐证。全量输入空间不变量由
 * 属性测试任务 3.5（Property 40）覆盖。</p>
 */
class JwtServiceTest {

    /** 可手动推进的时钟。 */
    private static final class MutableClock extends Clock {
        private final AtomicReference<Instant> now;

        MutableClock(Instant start) {
            this.now = new AtomicReference<>(start);
        }

        void advance(Duration d) {
            now.updateAndGet(i -> i.plus(d));
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now.get();
        }
    }

    private static final String SECRET = "unit-test-secret";

    private JwtService newService(MutableClock clock) {
        return new JwtService(SECRET, "rental-platform",
                Duration.ofDays(7), Duration.ofHours(8), clock);
    }

    @Test
    void issueTenantToken_isValidAndCarriesSubject() {
        MutableClock clock = new MutableClock(Instant.parse("2025-01-01T00:00:00Z"));
        JwtService jwt = newService(clock);

        String token = jwt.issueTenantToken(42L);
        Claims claims = jwt.parse(token);

        assertThat(claims.getSubject()).isEqualTo("42");
        assertThat(claims.get(JwtService.CLAIM_SUBJECT_TYPE, String.class)).isEqualTo("tenant");
        assertThat(claims.getIssuer()).isEqualTo("rental-platform");
        assertThat(jwt.isValid(token)).isTrue();
    }

    @Test
    void tenantToken_expiresAfterSevenDays() {
        MutableClock clock = new MutableClock(Instant.parse("2025-01-01T00:00:00Z"));
        JwtService jwt = newService(clock);
        String token = jwt.issueTenantToken(1L);

        // 7 天差 1 秒：仍有效
        clock.advance(Duration.ofDays(7).minusSeconds(1));
        assertThat(jwt.isValid(token)).isTrue();

        // 超过 7 天：过期 → 抛 UnauthorizedException
        clock.advance(Duration.ofSeconds(2));
        assertThat(jwt.isValid(token)).isFalse();
        assertThatThrownBy(() -> jwt.parse(token))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void tamperedToken_isRejected() {
        MutableClock clock = new MutableClock(Instant.parse("2025-01-01T00:00:00Z"));
        JwtService jwt = newService(clock);
        String token = jwt.issueTenantToken(7L);

        // 篡改最后一个字符（签名部分）
        String tampered = token.substring(0, token.length() - 1)
                + (token.endsWith("a") ? "b" : "a");
        assertThatThrownBy(() -> jwt.parse(tampered))
                .isInstanceOf(UnauthorizedException.class);
        assertThat(jwt.isValid(tampered)).isFalse();
    }

    @Test
    void tokenSignedByDifferentKey_isRejected() {
        MutableClock clock = new MutableClock(Instant.parse("2025-01-01T00:00:00Z"));
        JwtService issuer = newService(clock);
        JwtService verifier = new JwtService("a-totally-different-secret", "rental-platform",
                Duration.ofDays(7), Duration.ofHours(8), clock);

        String token = issuer.issueTenantToken(5L);
        assertThatThrownBy(() -> verifier.parse(token))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void wrongIssuer_isRejected() {
        MutableClock clock = new MutableClock(Instant.parse("2025-01-01T00:00:00Z"));
        JwtService issuer = new JwtService(SECRET, "someone-else",
                Duration.ofDays(7), Duration.ofHours(8), clock);
        JwtService verifier = newService(clock);

        String token = issuer.issueTenantToken(5L);
        assertThatThrownBy(() -> verifier.parse(token))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void missingOrBlankToken_isRejected() {
        JwtService jwt = newService(new MutableClock(Instant.parse("2025-01-01T00:00:00Z")));
        assertThatThrownBy(() -> jwt.parse(null)).isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> jwt.parse("   ")).isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> jwt.parse("not.a.jwt")).isInstanceOf(UnauthorizedException.class);
        assertThat(jwt.isValid(null)).isFalse();
    }

    @Test
    void issue_rejectsInvalidArguments() {
        JwtService jwt = newService(new MutableClock(Instant.parse("2025-01-01T00:00:00Z")));
        assertThatThrownBy(() -> jwt.issue("", Map.of(), Duration.ofMinutes(5)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> jwt.issue("sub", Map.of(), Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> jwt.issue("sub", Map.of(), Duration.ofMinutes(-1)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void customClaims_arePreserved() {
        MutableClock clock = new MutableClock(Instant.parse("2025-01-01T00:00:00Z"));
        JwtService jwt = newService(clock);
        String token = jwt.issue("100", Map.of("role", "agent", "n", 7), Duration.ofHours(1));
        Claims claims = jwt.parse(token);
        assertThat(claims.get("role", String.class)).isEqualTo("agent");
        assertThat(claims.get("n", Integer.class)).isEqualTo(7);
    }

    @Test
    void verification_isFastWellUnderOneSecond() {
        MutableClock clock = new MutableClock(Instant.parse("2025-01-01T00:00:00Z"));
        JwtService jwt = newService(clock);
        String token = jwt.issueTenantToken(9L);

        // 预热：触发 JIT 编译与类加载，避免首次调用的冷启动开销污染计时（在负载较高的 CI 上尤为重要）
        for (int i = 0; i < 200; i++) {
            jwt.parse(token);
        }

        int iterations = 1000;
        long start = System.nanoTime();
        for (int i = 0; i < iterations; i++) {
            jwt.parse(token);
        }
        long elapsedMillis = (System.nanoTime() - start) / 1_000_000;
        // 需求 26.1：单次校验须 ≤1 秒。此处以 1000 次校验的平均耗时断言单次远低于 1 秒，
        // 既验证需求又规避总耗时受机器负载波动影响的脆弱性。
        double perOpMillis = (double) elapsedMillis / iterations;
        assertThat(perOpMillis)
                .as("单次令牌校验平均耗时须远低于 1 秒（需求 26.1）")
                .isLessThan(50.0);
    }
}
