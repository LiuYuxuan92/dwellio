package com.rental.platform.auth.lockout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * {@link LockoutPolicy} 纯函数判定的示例与边界单元测试。
 *
 * <p>覆盖需求 26.5（账户登录：15 分钟窗口 5 次失败锁定 15 分钟）与 1.5（验证码：10 分钟 5 次
 * 错误锁定 10 分钟）的判定语义；全量输入空间的不变量由属性测试任务 3.5（Property 40）覆盖。</p>
 */
class LockoutPolicyTest {

    private static final Instant BASE = Instant.parse("2025-01-01T00:00:00Z");

    private final LockoutPolicy login = LockoutPolicy.accountLogin();
    private final LockoutPolicy code = LockoutPolicy.verificationCode();

    /** 构造从 BASE 起、相邻间隔 stepSeconds 秒的 count 个失败时间戳。 */
    private static List<Instant> failuresEvery(long stepSeconds, int count) {
        List<Instant> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            list.add(BASE.plusSeconds(stepSeconds * i));
        }
        return list;
    }

    @Test
    void fewerThanThreshold_notLocked() {
        List<Instant> failures = failuresEvery(60, 4); // 仅 4 次
        assertThat(login.decide(failures, BASE.plusSeconds(240)).locked()).isFalse();
    }

    @Test
    void fiveFailuresWithinWindow_locksForLockDuration() {
        // 5 次失败，间隔 1 分钟，跨度 4 分钟 < 15 分钟窗口 → 第 5 次（t=4min）触发锁定 15 分钟
        List<Instant> failures = failuresEvery(60, 5);
        Instant trigger = BASE.plusSeconds(240);

        LockoutDecision atTrigger = login.decide(failures, trigger);
        assertThat(atTrigger.locked()).isTrue();
        assertThat(atTrigger.remaining()).isEqualTo(Duration.ofMinutes(15));

        // 锁定中点
        LockoutDecision mid = login.decide(failures, trigger.plus(Duration.ofMinutes(7)));
        assertThat(mid.locked()).isTrue();
        assertThat(mid.remaining()).isEqualTo(Duration.ofMinutes(8));
    }

    @Test
    void lockExpiresExactlyAfterLockDuration() {
        List<Instant> failures = failuresEvery(60, 5);
        Instant trigger = BASE.plusSeconds(240);
        // 恰好锁定时长后：now == trigger + 15min，区间为左闭右开，应已解锁
        Instant lockEnd = trigger.plus(Duration.ofMinutes(15));
        assertThat(login.decide(failures, lockEnd).locked()).isFalse();
        // 解锁前 1 秒仍锁定
        assertThat(login.decide(failures, lockEnd.minusSeconds(1)).locked()).isTrue();
    }

    @Test
    void fiveFailuresSpanningBeyondWindow_notLocked() {
        // 5 次失败间隔 4 分钟，跨度 16 分钟 > 15 分钟窗口 → 不触发
        List<Instant> failures = failuresEvery(240, 5);
        Instant fifth = BASE.plusSeconds(240 * 4);
        assertThat(login.decide(failures, fifth).locked()).isFalse();
    }

    @Test
    void slidingWindow_lastFiveWithinWindowTriggers() {
        // 6 次失败：第 1 次很早，后 5 次集中在窗口内 → 后 5 次触发锁定
        List<Instant> failures = new ArrayList<>();
        failures.add(BASE); // 很早的一次
        for (int i = 0; i < 5; i++) {
            failures.add(BASE.plus(Duration.ofMinutes(60)).plusSeconds(i * 30L));
        }
        Instant trigger = BASE.plus(Duration.ofMinutes(60)).plusSeconds(4 * 30L);
        LockoutDecision d = login.decide(failures, trigger);
        assertThat(d.locked()).isTrue();
        assertThat(d.remaining()).isEqualTo(Duration.ofMinutes(15));
    }

    @Test
    void beforeTrigger_notLockedEvenIfFutureFailuresExist() {
        // 评估时刻早于第 5 次失败 → 此时尚未触发
        List<Instant> failures = failuresEvery(60, 5);
        Instant beforeFifth = BASE.plusSeconds(239);
        assertThat(login.decide(failures, beforeFifth).locked()).isFalse();
    }

    @Test
    void unorderedInput_isHandled() {
        List<Instant> failures = new ArrayList<>(failuresEvery(60, 5));
        java.util.Collections.shuffle(failures, new java.util.Random(42));
        Instant trigger = BASE.plusSeconds(240);
        assertThat(login.decide(failures, trigger).locked()).isTrue();
    }

    @Test
    void inputListNotMutated() {
        List<Instant> failures = new ArrayList<>(failuresEvery(60, 5));
        List<Instant> snapshot = new ArrayList<>(failures);
        login.decide(failures, BASE.plusSeconds(240));
        assertThat(failures).isEqualTo(snapshot);
    }

    @Test
    void codePolicy_usesTenMinuteWindowAndLock() {
        // 验证码：5 次错误间隔 1 分钟（跨度 4 分钟 < 10 分钟）→ 锁定 10 分钟
        List<Instant> failures = failuresEvery(60, 5);
        Instant trigger = BASE.plusSeconds(240);
        LockoutDecision d = code.decide(failures, trigger);
        assertThat(d.locked()).isTrue();
        assertThat(d.remaining()).isEqualTo(Duration.ofMinutes(10));
    }

    @Test
    void nullOrEmptyFailures_notLocked() {
        assertThat(login.decide(null, BASE).locked()).isFalse();
        assertThat(login.decide(List.of(), BASE).locked()).isFalse();
    }

    @Test
    void remainingSeconds_roundsUp() {
        List<Instant> failures = failuresEvery(60, 5);
        Instant trigger = BASE.plusSeconds(240);
        // 距解锁还剩 0.5 秒 → remainingSeconds 向上取整为 1
        Instant near = trigger.plus(Duration.ofMinutes(15)).minusMillis(500);
        LockoutDecision d = login.decide(failures, near);
        assertThat(d.locked()).isTrue();
        assertThat(d.remainingSeconds()).isEqualTo(1L);
    }

    @Test
    void constructor_rejectsInvalidArgs() {
        assertThatThrownBy(() -> new LockoutPolicy(Duration.ZERO, 5, Duration.ofMinutes(15)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LockoutPolicy(Duration.ofMinutes(15), 0, Duration.ofMinutes(15)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LockoutPolicy(Duration.ofMinutes(15), 5, Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void unlockedDecision_hasZeroRemaining() {
        LockoutDecision d = new LockoutDecision(false, Duration.ofMinutes(5));
        // 紧凑构造器规范化：未锁定剩余时长恒为 0
        assertThat(d.remaining()).isEqualTo(Duration.ZERO);
        assertThat(d.remainingSeconds()).isZero();
    }
}
