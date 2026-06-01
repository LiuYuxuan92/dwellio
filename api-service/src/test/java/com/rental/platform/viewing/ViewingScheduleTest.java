package com.rental.platform.viewing;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

/**
 * {@link ViewingSchedule} 纯判定单元测试（任务 7.6，需求 3.5/7.8）。
 */
class ViewingScheduleTest {

    private static final LocalDateTime EXPECT = LocalDateTime.of(2026, 1, 1, 15, 0, 0);

    // ---- 看房前提醒（需求 3.5） ----

    @Test
    void remind_exactly60MinBefore_isTrue() {
        assertThat(ViewingSchedule.shouldRemind(
                ViewingStatus.CONFIRMED, EXPECT, EXPECT.minusMinutes(60))).isTrue();
    }

    @Test
    void remind_withinTolerance_isTrue() {
        assertThat(ViewingSchedule.shouldRemind(
                ViewingStatus.CONFIRMED, EXPECT, EXPECT.minusMinutes(65))).isTrue();
        assertThat(ViewingSchedule.shouldRemind(
                ViewingStatus.CONFIRMED, EXPECT, EXPECT.minusMinutes(55))).isTrue();
    }

    @Test
    void remind_outsideTolerance_isFalse() {
        assertThat(ViewingSchedule.shouldRemind(
                ViewingStatus.CONFIRMED, EXPECT, EXPECT.minusMinutes(70))).isFalse();
        assertThat(ViewingSchedule.shouldRemind(
                ViewingStatus.CONFIRMED, EXPECT, EXPECT.minusMinutes(50))).isFalse();
    }

    @Test
    void remind_nonConfirmedStatus_isFalse() {
        assertThat(ViewingSchedule.shouldRemind(
                ViewingStatus.PENDING_CONFIRM, EXPECT, EXPECT.minusMinutes(60))).isFalse();
        assertThat(ViewingSchedule.shouldRemind(
                ViewingStatus.COMPLETED, EXPECT, EXPECT.minusMinutes(60))).isFalse();
    }

    // ---- 逾期转待跟进（需求 7.8） ----

    @Test
    void followUp_moreThan24hAfter_isTrue() {
        assertThat(ViewingSchedule.shouldFollowUp(
                ViewingStatus.CONFIRMED, EXPECT, EXPECT.plusHours(24).plusSeconds(1))).isTrue();
    }

    @Test
    void followUp_exactly24hAfter_isFalse() {
        // "超过"24 小时才触发；恰好 24h 尚未超过
        assertThat(ViewingSchedule.shouldFollowUp(
                ViewingStatus.CONFIRMED, EXPECT, EXPECT.plusHours(24))).isFalse();
    }

    @Test
    void followUp_within24h_isFalse() {
        assertThat(ViewingSchedule.shouldFollowUp(
                ViewingStatus.CONFIRMED, EXPECT, EXPECT.plusHours(10))).isFalse();
    }

    @Test
    void followUp_nonConfirmedStatus_isFalse() {
        assertThat(ViewingSchedule.shouldFollowUp(
                ViewingStatus.COMPLETED, EXPECT, EXPECT.plusHours(48))).isFalse();
        assertThat(ViewingSchedule.shouldFollowUp(
                ViewingStatus.PENDING_CONFIRM, EXPECT, EXPECT.plusHours(48))).isFalse();
    }
}
