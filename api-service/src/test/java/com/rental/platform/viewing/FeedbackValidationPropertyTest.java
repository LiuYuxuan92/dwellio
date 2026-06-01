package com.rental.platform.viewing;

import static org.assertj.core.api.Assertions.assertThat;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.StringLength;

/**
 * Property 16 的属性测试：带看反馈录入校验（任务 7.5）。
 *
 * <p>Feature: house-rental-platform, Property 16: 带看反馈录入校验——对任意反馈内容，AgentViewingService
 * 当且仅当反馈长度为 1–1000 字符时允许由"已确认"转"已完成"并持久化反馈；否则拒绝且状态不变。</p>
 *
 * <p><b>Validates: Requirements 7.4, 7.7</b></p>
 *
 * <h2>测试策略</h2>
 * <p>被测对象为纯函数 {@link ViewingRules#isFeedbackValid}。对任意长度字符串断言"合法 ⇔ 1 ≤ 长度 ≤ 1000"，
 * 并显式覆盖边界：null/空串非法、长度 1 合法、长度 1000 合法、长度 1001 非法。</p>
 */
// Feature: house-rental-platform, Property 16: 带看反馈录入校验
class FeedbackValidationPropertyTest {

    /** 合法 ⇔ 1 ≤ 长度 ≤ 1000（对任意长度字符串）。 */
    @Property(tries = 500)
    void validity_iffLengthInOneToThousand(
            @ForAll @IntRange(min = 0, max = 1500) int length) {
        String feedback = "x".repeat(length);
        boolean actual = ViewingRules.isFeedbackValid(feedback);
        boolean expected = length >= 1 && length <= 1000;
        assertThat(actual)
                .as("长度 %d 的反馈合法性应与规约一致", length)
                .isEqualTo(expected);
    }

    /** 任意 1–1000 长度内容（含多字节字符）均合法。 */
    @Property(tries = 300)
    void anyContentWithinRange_isValid(
            @ForAll @StringLength(min = 1, max = 1000) String feedback) {
        assertThat(ViewingRules.isFeedbackValid(feedback)).isTrue();
    }

    /** 边界：null/空串非法；长度 1/1000 合法；长度 1001 非法。 */
    @Property(tries = 1)
    void boundaryCases() {
        assertThat(ViewingRules.isFeedbackValid(null)).isFalse();
        assertThat(ViewingRules.isFeedbackValid("")).isFalse();
        assertThat(ViewingRules.isFeedbackValid("x")).isTrue();
        assertThat(ViewingRules.isFeedbackValid("x".repeat(1000))).isTrue();
        assertThat(ViewingRules.isFeedbackValid("x".repeat(1001))).isFalse();
    }
}
