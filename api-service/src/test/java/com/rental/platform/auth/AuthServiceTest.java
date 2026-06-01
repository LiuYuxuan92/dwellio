package com.rental.platform.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import com.rental.platform.auth.lockout.DefaultLockoutService;
import com.rental.platform.auth.lockout.InMemoryFailureRecordStore;
import com.rental.platform.auth.lockout.LockoutPolicy;
import com.rental.platform.common.exception.UnauthorizedException;

/**
 * {@link AuthService} 门面的示例单元测试。
 *
 * <p>以内存锁定存储 + 固定时钟（无需活动 Redis）验证令牌签发/校验与登录/验证码锁定原语的协作，
 * 覆盖需求 26.1/26.2/26.5/1.1/1.5。</p>
 */
class AuthServiceTest {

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

    private AuthService newAuthService(MutableClock clock) {
        JwtService jwt = new JwtService("auth-facade-secret", "rental-platform",
                Duration.ofDays(7), Duration.ofHours(8), clock);
        DefaultLockoutService lockout = new DefaultLockoutService(
                new InMemoryFailureRecordStore(),
                LockoutPolicy.accountLogin(),
                LockoutPolicy.verificationCode(),
                clock);
        return new AuthService(jwt, lockout);
    }

    @Test
    void issueAndVerifyTenantToken() {
        MutableClock clock = new MutableClock(Instant.parse("2025-01-01T00:00:00Z"));
        AuthService auth = newAuthService(clock);

        String token = auth.issueTenantToken(123L);
        assertThat(auth.verify(token).getSubject()).isEqualTo("123");
        assertThat(auth.isTokenValid(token)).isTrue();
    }

    @Test
    void verifyExpiredToken_throws401() {
        MutableClock clock = new MutableClock(Instant.parse("2025-01-01T00:00:00Z"));
        AuthService auth = newAuthService(clock);
        String token = auth.issueTenantToken(1L);

        clock.advance(Duration.ofDays(8));
        assertThatThrownBy(() -> auth.verify(token)).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void ensureLoginAllowed_throwsWhenLocked() {
        MutableClock clock = new MutableClock(Instant.parse("2025-01-01T00:00:00Z"));
        AuthService auth = newAuthService(clock);
        String account = "13800000000";

        assertThatCode(() -> auth.ensureLoginAllowed(account)).doesNotThrowAnyException();

        for (int i = 0; i < 5; i++) {
            auth.recordLoginFailure(account);
            clock.advance(Duration.ofSeconds(10));
        }
        assertThatThrownBy(() -> auth.ensureLoginAllowed(account))
                .isInstanceOf(UnauthorizedException.class);
        assertThat(auth.loginLockRemaining(account)).isPositive();
    }

    @Test
    void resetLoginFailures_unlocksCounting() {
        MutableClock clock = new MutableClock(Instant.parse("2025-01-01T00:00:00Z"));
        AuthService auth = newAuthService(clock);
        String account = "u-1";

        for (int i = 0; i < 4; i++) {
            auth.recordLoginFailure(account);
            clock.advance(Duration.ofSeconds(10));
        }
        auth.resetLoginFailures(account);
        assertThatCode(() -> auth.ensureLoginAllowed(account)).doesNotThrowAnyException();
    }

    @Test
    void ensureCodeVerifyAllowed_throwsWhenLocked() {
        MutableClock clock = new MutableClock(Instant.parse("2025-01-01T00:00:00Z"));
        AuthService auth = newAuthService(clock);
        String phone = "13900000000";

        for (int i = 0; i < 5; i++) {
            auth.recordCodeFailure(phone);
            clock.advance(Duration.ofSeconds(10));
        }
        assertThatThrownBy(() -> auth.ensureCodeVerifyAllowed(phone))
                .isInstanceOf(UnauthorizedException.class);
    }
}
