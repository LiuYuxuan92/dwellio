package com.rental.platform.viewing;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.LongRange;

/**
 * Property 8 的属性测试：预约时间窗校验（任务 7.2）。
 *
 * <p>Feature: house-rental-platform, Property 8: 预约时间窗校验——对任意期望看房时间，ViewingService 当且仅当
 * 该时间严格晚于当前时刻且不晚于当前 + 30 自然日时判定其可创建"待确认"带看；否则拒绝（不建记录）。</p>
 *
 * <p><b>Validates: Requirements 3.1, 3.2, 3.7</b></p>
 *
 * <h2>测试策略</h2>
 * <p>被测对象为纯函数 {@link ViewingRules#isReservationTimeValid}。以一个固定 {@code now} 为基准，
 * 生成相对 {@code now} 的任意秒偏移（覆盖过去、现在、近未来、恰好 30 天、超 30 天），与一个测试内
 * 独立编写的验收规约（oracle）逐例对照，并显式断言三处边界：等于 now 非法、now+1s 合法、恰好 30 天合法、
 * 30 天+1s 非法。</p>
 */
// Feature: house-rental-platform, Property 8: 预约时间窗校验
class ReservationWindowPropertyTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 1, 12, 0, 0);
    private static final long WINDOW_SECONDS = ViewingRules.RESERVATION_WINDOW.getSeconds();

    /** 校验结果恒等于独立 oracle：合法 ⇔ now < t ≤ now+30天。 */
    @Property(tries = 600)
    void validity_equalsIndependentOracle(
            @ForAll @LongRange(min = -100_000L, max = 3_000_000L) long offsetSeconds) {
        LocalDateTime expectTime = NOW.plusSeconds(offsetSeconds);
        boolean actual = ViewingRules.isReservationTimeValid(expectTime, NOW);
        // 独立 oracle：严格晚于 now 且不晚于 now + 30 天（闭上界）
        boolean expected = offsetSeconds > 0 && offsetSeconds <= WINDOW_SECONDS;
        assertThat(actual)
                .as("offsetSeconds=%d 时预约时间窗判定应与独立规约一致", offsetSeconds)
                .isEqualTo(expected);
    }

    /** 边界：等于 now 非法；now+1s 合法；恰好 30 天合法；30 天+1s 非法；null 非法。 */
    @Property(tries = 1)
    void boundaryCases() {
        assertThat(ViewingRules.isReservationTimeValid(NOW, NOW)).isFalse();
        assertThat(ViewingRules.isReservationTimeValid(NOW.plusSeconds(1), NOW)).isTrue();
        assertThat(ViewingRules.isReservationTimeValid(NOW.plusSeconds(WINDOW_SECONDS), NOW)).isTrue();
        assertThat(ViewingRules.isReservationTimeValid(NOW.plusSeconds(WINDOW_SECONDS + 1), NOW)).isFalse();
        assertThat(ViewingRules.isReservationTimeValid(null, NOW)).isFalse();
    }
}
