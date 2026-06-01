package com.rental.platform.auth.lockout;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

/**
 * {@link DefaultLockoutService} 的示例单元测试。
 *
 * <p>使用 {@link InMemoryFailureRecordStore}（无需活动 Redis）与可推进的固定时钟，验证账户登录与
 * 验证码两类锁定的端到端行为：连续 5 次失败触发锁定、锁定期拒绝、锁定到期解锁、成功后重置计数、
 * 两类键互相隔离（需求 26.5 / 1.5）。</p>
 */
class DefaultLockoutServiceTest {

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
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now.get();
        }
    }

    private DefaultLockoutService newService(MutableClock clock) {
        return new DefaultLockoutService(
                new InMemoryFailureRecordStore(),
                LockoutPolicy.accountLogin(),
                LockoutPolicy.verificationCode(),
                clock);
    }

    @Test
    void fiveLoginFailures_locksAccount() {
        MutableClock clock = new MutableClock(Instant.parse("2025-01-01T00:00:00Z"));
        DefaultLockoutService svc = newService(clock);
        String account = "13800000000";

        for (int i = 0; i < 4; i++) {
            svc.recordLoginFailure(account);
            clock.advance(Duration.ofSeconds(30));
            assertThat(svc.isLoginLocked(account)).as("第 %d 次失败后不应锁定", i + 1).isFalse();
        }
        LockoutDecision afterFifth = svc.recordLoginFailure(account);
        assertThat(afterFifth.locked()).isTrue();
        assertThat(afterFifth.remaining()).isEqualTo(Duration.ofMinutes(15));
        assertThat(svc.isLoginLocked(account)).isTrue();
    }

    @Test
    void lockReleasesAfterFifteenMinutes() {
        MutableClock clock = new MutableClock(Instant.parse("2025-01-01T00:00:00Z"));
        DefaultLockoutService svc = newService(clock);
        String account = "user-1";

        for (int i = 0; i < 5; i++) {
            svc.recordLoginFailure(account);
            clock.advance(Duration.ofSeconds(10));
        }
        assertThat(svc.isLoginLocked(account)).isTrue();

        // 推进到锁定到期之后
        clock.advance(Duration.ofMinutes(15));
        assertThat(svc.isLoginLocked(account)).isFalse();
    }

    @Test
    void resetLogin_clearsFailureCount() {
        MutableClock clock = new MutableClock(Instant.parse("2025-01-01T00:00:00Z"));
        DefaultLockoutService svc = newService(clock);
        String account = "user-2";

        for (int i = 0; i < 4; i++) {
            svc.recordLoginFailure(account);
            clock.advance(Duration.ofSeconds(10));
        }
        svc.resetLogin(account); // 登录成功
        // 重置后再失败 4 次不应锁定（计数从 0 重新累计）
        for (int i = 0; i < 4; i++) {
            svc.recordLoginFailure(account);
            clock.advance(Duration.ofSeconds(10));
        }
        assertThat(svc.isLoginLocked(account)).isFalse();
    }

    @Test
    void codeAndLoginKeysAreIsolated() {
        MutableClock clock = new MutableClock(Instant.parse("2025-01-01T00:00:00Z"));
        DefaultLockoutService svc = newService(clock);
        String phone = "13900000000";

        // 5 次登录失败锁定登录，但不应影响验证码
        for (int i = 0; i < 5; i++) {
            svc.recordLoginFailure(phone);
            clock.advance(Duration.ofSeconds(10));
        }
        assertThat(svc.isLoginLocked(phone)).isTrue();
        assertThat(svc.isCodeLocked(phone)).isFalse();
    }

    @Test
    void fiveCodeErrors_locksCodeVerificationForTenMinutes() {
        MutableClock clock = new MutableClock(Instant.parse("2025-01-01T00:00:00Z"));
        DefaultLockoutService svc = newService(clock);
        String phone = "13700000000";

        LockoutDecision last = null;
        for (int i = 0; i < 5; i++) {
            last = svc.recordCodeFailure(phone);
            if (i < 4) {
                clock.advance(Duration.ofSeconds(30));
            }
        }
        assertThat(last).isNotNull();
        assertThat(last.locked()).isTrue();
        assertThat(last.remaining()).isEqualTo(Duration.ofMinutes(10));
    }

    @Test
    void codeErrorsSpreadBeyondTenMinutes_notLocked() {
        MutableClock clock = new MutableClock(Instant.parse("2025-01-01T00:00:00Z"));
        DefaultLockoutService svc = newService(clock);
        String phone = "13600000000";

        // 每 3 分钟错一次，5 次跨度 12 分钟 > 10 分钟窗口 → 不应锁定
        LockoutDecision last = null;
        for (int i = 0; i < 5; i++) {
            last = svc.recordCodeFailure(phone);
            clock.advance(Duration.ofMinutes(3));
        }
        assertThat(last.locked()).isFalse();
    }
}
