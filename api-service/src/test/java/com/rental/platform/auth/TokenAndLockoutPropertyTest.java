package com.rental.platform.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import com.rental.platform.auth.lockout.LockoutDecision;
import com.rental.platform.auth.lockout.LockoutPolicy;
import com.rental.platform.common.exception.UnauthorizedException;

import io.jsonwebtoken.Claims;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;

/**
 * Property 40（令牌校验与账户锁定）的属性测试。
 *
 * <p>对应设计文档正确性属性 <b>Property 40</b>，覆盖两条彼此独立的不变量：</p>
 * <ol>
 *   <li><b>令牌校验（需求 26.1）</b>：{@link JwtService} 放行请求 <b>当且仅当</b>令牌签名有效且未过期。
 *       本测试以可推进时钟生成令牌，并在签名维度（正确密钥 / 不同密钥 / 篡改）与时间维度
 *       （过期前 / 过期后）上做全组合断言：仅"正确密钥 ∧ 未篡改 ∧ 过期前"放行，其余一律拒绝
 *       （{@link JwtService#isValid} 为 {@code false}，{@link JwtService#parse} 抛
 *       {@link UnauthorizedException}）。</li>
 *   <li><b>账户锁定（需求 26.5）</b>：驱动纯函数 {@link LockoutPolicy#decide} 验证"15 分钟滚动
 *       窗口内连续 5 次失败 → 自第 5 次失败起锁定 15 分钟"。包含：与语义参考实现（oracle）逐例对比、
 *       少于阈值绝不锁定、恰好 5 次窗口内时锁定区间为 {@code [trigger, trigger+15min)}。</li>
 * </ol>
 *
 * <p>{@link LockoutPolicy#decide} 为不依赖外部组件的纯函数；{@link JwtService} 注入固定/可推进
 * {@link Clock}，因此两类属性均可在不连接 Redis、网络或系统时钟的前提下做确定性断言。</p>
 */
class TokenAndLockoutPropertyTest {

    // =====================================================================
    // 公共：可设定时刻的时钟（签发与校验可处于不同时刻，但共享同一时钟实例）
    // =====================================================================

    /** 可设定当前时刻的时钟，用于让签发与校验发生在不同时间点。 */
    private static final class SettableClock extends Clock {
        private final AtomicReference<Instant> now;

        SettableClock(Instant start) {
            this.now = new AtomicReference<>(start);
        }

        void set(Instant instant) {
            now.set(instant);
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

    // =====================================================================
    // 第一部分：令牌校验（需求 26.1）——放行 iff 签名有效且未过期
    // =====================================================================

    /** 校验方使用的规范密钥与签发方（始终一致）。 */
    private static final String CANON_SECRET = "canonical-jwt-secret-for-property-test";
    private static final String DIFFERENT_SECRET = "a-totally-different-secret-value";
    private static final String ISSUER = "rental-platform";

    /** 主体生成器：非空白字母数字串（1–20）。 */
    @Provide
    Arbitrary<String> subjects() {
        return Arbitraries.strings().alpha().numeric().ofMinLength(1).ofMaxLength(20);
    }

    // Feature: house-rental-platform, Property 40: 令牌校验与账户锁定——对任意 会话令牌，AuthService 放行请求当且仅当令牌签名有效且未过期；对任意 同一账户在 15 分钟滚动窗口内的登录失败序列，当连续失败达到 5 次时锁定登录 15 分钟，并在锁定期内拒绝全部登录请求。
    @Property(tries = 300)
    void token_isAccepted_iff_signatureValidAndNotExpired(
            @ForAll("subjects") String subject,
            @ForAll @LongRange(min = 1_700_000_000L, max = 1_800_000_000L) long issueEpochSecond,
            @ForAll @LongRange(min = 60L, max = 7L * 24 * 3600) long ttlSeconds,
            @ForAll boolean useCorrectSecret,
            @ForAll boolean tamper,
            @ForAll boolean afterExpiry,
            @ForAll @LongRange(min = 0L, max = 1_000_000L) long rawOffset) {

        // 签发时刻对齐到整秒（issue() 内部将 iat 截断到秒，整秒可消除亚秒歧义）。
        Instant issueInstant = Instant.ofEpochSecond(issueEpochSecond);
        Duration ttl = Duration.ofSeconds(ttlSeconds);

        // 校验时刻：过期前取 [0, ttl-1]，过期后取 [ttl+1, ttl+3600]，刻意避开恰好 == ttl 的边界秒，
        // 使每个用例都"明确未过期"或"明确已过期"，与期望判定一一对应。
        long offsetSeconds = afterExpiry
                ? ttlSeconds + 1 + (rawOffset % 3600)
                : (rawOffset % ttlSeconds);
        Instant checkInstant = issueInstant.plusSeconds(offsetSeconds);

        SettableClock clock = new SettableClock(issueInstant);

        // 校验方：恒用规范密钥与签发方。
        JwtService verifier = new JwtService(CANON_SECRET, ISSUER,
                Duration.ofDays(7), Duration.ofHours(8), clock);
        // 签发方：按维度选择规范密钥或不同密钥（不同密钥 ⇒ 校验方验签失败）。
        JwtService issuerService = useCorrectSecret
                ? verifier
                : new JwtService(DIFFERENT_SECRET, ISSUER, Duration.ofDays(7), Duration.ofHours(8), clock);

        // 在签发时刻签发令牌。
        String token = issuerService.issue(subject, Map.of(JwtService.CLAIM_SUBJECT_TYPE, "tenant"), ttl);
        if (tamper) {
            token = tamperSignature(token);
        }

        // 推进时钟至校验时刻后再校验。
        clock.set(checkInstant);

        boolean signatureValid = useCorrectSecret && !tamper;
        boolean notExpired = !afterExpiry;
        boolean expectedAllow = signatureValid && notExpired;

        final String finalToken = token;

        // 不变量：isValid 当且仅当 签名有效 ∧ 未过期。
        assertThat(verifier.isValid(finalToken))
                .as("放行 iff 签名有效(%s) 且 未过期(%s)", signatureValid, notExpired)
                .isEqualTo(expectedAllow);

        if (expectedAllow) {
            Claims claims = verifier.parse(finalToken);
            assertThat(claims.getSubject()).isEqualTo(subject);
            assertThat(claims.getIssuer()).isEqualTo(ISSUER);
        } else {
            assertThatThrownBy(() -> verifier.parse(finalToken))
                    .as("无效/过期令牌的 parse 必须抛 UnauthorizedException")
                    .isInstanceOf(UnauthorizedException.class);
        }
    }

    /**
     * 在 JWT 的签名段（第三段）中部替换一个字符，确定性地使签名失效。
     *
     * <p>替换中部字符可保证解码出的签名字节必然改变（避免末位仅含填充位、翻转后可能等价的极端情形），
     * 因此对正确密钥而言验签必然失败。</p>
     */
    private static String tamperSignature(String token) {
        int lastDot = token.lastIndexOf('.');
        String head = token.substring(0, lastDot + 1);
        String sig = token.substring(lastDot + 1);
        if (sig.isEmpty()) {
            return token + "x"; // 理论上不会发生（HS256 必有签名段）
        }
        int idx = sig.length() / 2;
        char original = sig.charAt(idx);
        char replacement = (original == 'A') ? 'B' : 'A'; // 'A'/'B' 均为合法 base64url 字符且互异
        StringBuilder sb = new StringBuilder(sig);
        sb.setCharAt(idx, replacement);
        return head + sb;
    }

    // =====================================================================
    // 第二部分：账户锁定（需求 26.5）——驱动纯函数 LockoutPolicy.decide
    // =====================================================================

    private static final LockoutPolicy LOGIN = LockoutPolicy.accountLogin();
    private static final Instant LOCK_BASE = Instant.parse("2025-01-01T00:00:00Z");

    /**
     * 失败序列生成器：以 LOCK_BASE 为原点，生成 0–12 个落在 [0, 30min] 内的失败时间戳（秒粒度）。
     *
     * <p>30 分钟跨度恰为窗口（15min）的 2 倍，可自然覆盖"5 次集中于窗口内（触发）"与
     * "5 次跨度超出窗口（不触发）"两类情形；元素顺序由 jqwik 随机生成（{@code decide} 内部自排序）。</p>
     */
    @Provide
    Arbitrary<List<Instant>> failureSequences() {
        Arbitrary<Instant> oneFailure = Arbitraries.longs().between(0L, 30L * 60)
                .map(LOCK_BASE::plusSeconds);
        return oneFailure.list().ofMinSize(0).ofMaxSize(12);
    }

    /** 评估时刻生成器：覆盖首次失败之前、锁定中、锁定结束之后（[-60s, +60min]）。 */
    @Provide
    Arbitrary<Instant> evaluationTimes() {
        return Arbitraries.longs().between(-60L, 60L * 60).map(LOCK_BASE::plusSeconds);
    }

    // Feature: house-rental-platform, Property 40: 令牌校验与账户锁定——对任意 同一账户在 15 分钟滚动窗口内的登录失败序列，当连续失败达到 5 次时锁定登录 15 分钟，并在锁定期内拒绝全部登录请求。
    @Property(tries = 500)
    void lockout_decision_matchesRollingWindowSemantics(
            @ForAll("failureSequences") List<Instant> failures,
            @ForAll("evaluationTimes") Instant now) {

        LockoutDecision actual = LOGIN.decide(failures, now);
        LockoutDecision expected = referenceDecide(
                failures, now, LOGIN.window(), LOGIN.threshold(), LOGIN.lockDuration());

        assertThat(actual.locked())
                .as("锁定判定应与滚动窗口语义参考实现一致；失败序列=%s now=%s", failures, now)
                .isEqualTo(expected.locked());
        assertThat(actual.remaining())
                .as("剩余锁定时长应与参考实现一致")
                .isEqualTo(expected.remaining());

        // 派生不变量：锁定时剩余时长必落在 (0, lockDuration]；未锁定时恒为 0。
        if (actual.locked()) {
            assertThat(actual.remaining()).isGreaterThan(Duration.ZERO);
            assertThat(actual.remaining()).isLessThanOrEqualTo(LOGIN.lockDuration());
        } else {
            assertThat(actual.remaining()).isEqualTo(Duration.ZERO);
        }
    }

    // Feature: house-rental-platform, Property 40: 令牌校验与账户锁定——少于 5 次失败绝不锁定（阈值下界）。
    @Property(tries = 200)
    void lockout_fewerThanThreshold_isNeverLocked(
            @ForAll @IntRange(min = 0, max = 4) int count,
            @ForAll("failureSequences") List<Instant> pool,
            @ForAll("evaluationTimes") Instant now) {

        // 取至多 4 个（< 阈值 5）失败，无论其分布与评估时刻如何，都不应锁定。
        List<Instant> fewer = new ArrayList<>(pool.subList(0, Math.min(count, pool.size())));
        LockoutDecision d = LOGIN.decide(fewer, now);
        assertThat(d.locked())
                .as("少于阈值的失败次数(%d)不应锁定；失败=%s now=%s", fewer.size(), fewer, now)
                .isFalse();
        assertThat(d.remaining()).isEqualTo(Duration.ZERO);
    }

    // Feature: house-rental-platform, Property 40: 令牌校验与账户锁定——恰好 5 次窗口内失败时，锁定区间为 [第5次, 第5次+15min)。
    @Property(tries = 300)
    void lockout_exactlyFiveWithinWindow_locksFromFifthForFifteenMinutes(
            @ForAll("fiveWithinWindow") List<Long> stepsSeconds,
            @ForAll @LongRange(min = -120L, max = 20L * 60) long nowOffsetFromFifth) {

        // 由相邻步长构造 5 个严格按时间排列、整体跨度 ≤ 15min 的失败时间戳。
        List<Instant> failures = new ArrayList<>(5);
        long acc = 0;
        failures.add(LOCK_BASE);
        for (long step : stepsSeconds) {
            acc += step;
            failures.add(LOCK_BASE.plusSeconds(acc));
        }
        Instant trigger = failures.get(4); // 第 5 次失败时刻
        Instant lockEnd = trigger.plus(Duration.ofMinutes(15));
        Instant now = trigger.plusSeconds(nowOffsetFromFifth);

        boolean expectedLocked = !now.isBefore(trigger) && now.isBefore(lockEnd); // trigger <= now < lockEnd
        LockoutDecision d = LOGIN.decide(failures, now);

        assertThat(d.locked())
                .as("锁定 iff 第5次失败 <= now < 第5次+15min；失败=%s now=%s", failures, now)
                .isEqualTo(expectedLocked);
        if (expectedLocked) {
            assertThat(d.remaining()).isEqualTo(Duration.between(now, lockEnd));
        }
    }

    /**
     * 生成 4 个相邻步长（秒），保证 5 次失败整体跨度 ≤ 15min（每步 ≤ 225s，累计 ≤ 900s）。
     */
    @Provide
    Arbitrary<List<Long>> fiveWithinWindow() {
        return Combinators.combine(
                stepArb(), stepArb(), stepArb(), stepArb()
        ).as(List::of);
    }

    private static Arbitrary<Long> stepArb() {
        // 每相邻间隔 0–225 秒，4 段累计最多 900 秒 = 15 分钟，确保跨度不超过窗口。
        return Arbitraries.longs().between(0L, 225L);
    }

    // =====================================================================
    // 语义参考实现（oracle）：滚动窗口内 threshold 个连续失败跨度 ≤ window 即在第 threshold 次触发锁定
    // =====================================================================

    /**
     * 锁定语义的独立参考实现，用于与 {@link LockoutPolicy#decide} 逐例对比。
     *
     * <p>语义：将失败时间戳升序排列，对任意连续 {@code threshold} 个失败，若其跨度 ≤ {@code window}，
     * 则在第 {@code threshold} 个失败时刻 {@code trigger} 触发锁定，锁定区间 {@code [trigger, trigger+lock)}；
     * 在评估时刻 {@code now} 命中任一锁定区间即锁定，剩余时长取所有命中区间中最大者。</p>
     */
    private static LockoutDecision referenceDecide(
            List<Instant> failures, Instant now, Duration window, int threshold, Duration lock) {

        List<Instant> sorted = new ArrayList<>();
        if (failures != null) {
            for (Instant t : failures) {
                if (t != null) {
                    sorted.add(t);
                }
            }
        }
        if (sorted.size() < threshold) {
            return LockoutDecision.UNLOCKED;
        }
        sorted.sort(null);

        Duration maxRemaining = null;
        for (int i = 0; i + threshold - 1 < sorted.size(); i++) {
            Instant first = sorted.get(i);
            Instant last = sorted.get(i + threshold - 1);
            if (Duration.between(first, last).compareTo(window) <= 0) {
                Instant trigger = last;
                Instant lockEnd = trigger.plus(lock);
                if (!trigger.isAfter(now) && now.isBefore(lockEnd)) {
                    Duration remaining = Duration.between(now, lockEnd);
                    if (maxRemaining == null || remaining.compareTo(maxRemaining) > 0) {
                        maxRemaining = remaining;
                    }
                }
            }
        }
        return maxRemaining == null ? LockoutDecision.UNLOCKED : LockoutDecision.locked(maxRemaining);
    }
}
