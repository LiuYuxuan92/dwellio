package com.rental.platform.usercenter;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import com.rental.platform.usercenter.validation.UserCenterValidators;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.LongRange;

/**
 * Property 1（手机号绑定校验）的属性测试。
 *
 * <p>对应设计文档正确性属性 <b>Property 1</b>，校验需求 1.3：UserCenter <b>当且仅当</b>手机号符合中国大陆
 * 11 位格式、验证码为 6 位数字、且距其发送时刻未超过 300 秒时，才完成手机号绑定；否则拒绝并保持未绑定状态。</p>
 *
 * <p>被测充要判定为 {@link UserCenterValidators#canBindPhone(String, String, Instant, Instant)}
 * （设计文档明确指定其为 Property 1 的入口），它将"手机号格式 ∧ 验证码格式 ∧ 有效期"三项合取。
 * 本测试以一个<b>独立参考实现（oracle）</b>重新推导这三项条件——刻意不复用被测类的正则/工具方法，
 * 而以手写字符遍历与基于 epoch 毫秒的时间差判定——并断言被测结果与 oracle 的合取严格相等（双向蕴含，
 * 即"当且仅当"），与 {@code UserCenterValidatorsTest} 中的示例/边界单元测试互补。</p>
 *
 * <p>说明：本平台尚无独立的手机号绑定状态持久化组件，绑定的"完成/拒绝"由该充要判定唯一决定
 * （见 {@link UserCenterValidators} 的 Javadoc 约定），故"完成绑定 / 保持未绑定"等价于判定为
 * {@code true} / {@code false}。时间戳一律以毫秒粒度生成（{@link Instant#ofEpochMilli(long)}），
 * 消除亚毫秒纳秒带来的两种时间差算法的歧义，保证断言确定性。</p>
 *
 * <p>Validates: Requirements 1.3</p>
 */
// Feature: house-rental-platform, Property 1: 手机号绑定校验——对任意字符串形式的手机号与短信验证码，UserCenter 当且仅当手机号符合中国大陆 11 位格式、验证码为 6 位数字且距其发送时刻未超过 300 秒时才完成手机号绑定，否则拒绝并保持未绑定状态。
class PhoneBindingValidationPropertyTest {

    /** 验证码发送时刻基准（毫秒粒度，纳秒为 0）。 */
    private static final Instant ISSUED_AT = Instant.parse("2025-01-01T00:00:00Z");

    /** 验证码有效期上限（毫秒）：300 秒 = 300000 ms（需求 1.3）。 */
    private static final long VALIDITY_MILLIS = 300_000L;

    // ------------------------------------------------------------------
    // 生成器：手机号、验证码、当前时刻偏移
    // ------------------------------------------------------------------

    /**
     * 手机号候选生成器：混合"合法（以 1 开头的 11 位数字）"与多类"非法"形态，并以 5% 概率注入
     * {@code null}。即便"非法"分支偶然生成出恰好合法的串，断言仍与 oracle 比较，故不影响"当且仅当"判定。
     */
    @Provide
    Arbitrary<String> phoneCandidates() {
        // 合法：'1' + 10 位数字
        Arbitrary<String> valid =
                Arbitraries.strings().withCharRange('0', '9').ofLength(10).map(s -> "1" + s);
        // 11 位但首位非 1（格式非法）
        Arbitrary<String> wrongLead = Combinators.combine(
                        Arbitraries.chars().range('0', '9').filter(c -> c != '1'),
                        Arbitraries.strings().withCharRange('0', '9').ofLength(10))
                .as((lead, rest) -> lead + rest);
        // 长度非 11 的纯数字串（含空串、过短、过长）
        Arbitrary<String> wrongLength = Arbitraries.strings().withCharRange('0', '9')
                .ofMinLength(0).ofMaxLength(15)
                .filter(s -> s.length() != 11);
        // 含字母/符号的 11 位串（格式非法）
        Arbitrary<String> withNonDigits = Arbitraries.strings()
                .withCharRange('a', 'z').withCharRange('0', '9').withChars('-', '+', ' ')
                .ofLength(11);
        // 合法分支重复列入以提升"true"分支命中率
        return Arbitraries.oneOf(valid, valid, wrongLead, wrongLength, withNonDigits)
                .injectNull(0.05);
    }

    /**
     * 验证码候选生成器：混合"合法（6 位数字）"与多类"非法"形态，并以 5% 概率注入 {@code null}。
     */
    @Provide
    Arbitrary<String> codeCandidates() {
        Arbitrary<String> valid = Arbitraries.strings().withCharRange('0', '9').ofLength(6);
        Arbitrary<String> wrongLength = Arbitraries.strings().withCharRange('0', '9')
                .ofMinLength(0).ofMaxLength(10)
                .filter(s -> s.length() != 6);
        Arbitrary<String> withNonDigits = Arbitraries.strings()
                .withCharRange('a', 'z').withCharRange('0', '9')
                .ofLength(6)
                .filter(s -> !s.chars().allMatch(Character::isDigit));
        return Arbitraries.oneOf(valid, valid, wrongLength, withNonDigits)
                .injectNull(0.05);
    }

    // ------------------------------------------------------------------
    // 属性
    // ------------------------------------------------------------------

    /**
     * 主属性（充要判定）：对任意手机号、验证码与当前时刻偏移，{@code canBindPhone} 的结果严格等于独立
     * oracle 计算出的"手机号格式合法 ∧ 验证码格式合法 ∧ 有效期内"三项合取。
     *
     * <p>当前时刻偏移覆盖 [-60s, +360s]，自然横跨"时钟回拨（now &lt; issuedAt）""窗口内""恰好 300s
     * 边界""超出窗口"四类区间。</p>
     */
    // Feature: house-rental-platform, Property 1: 手机号绑定校验
    @Property(tries = 500)
    void canBindPhone_isTrue_iff_phoneFormatAndCodeFormatAndWithinValidity(
            @ForAll("phoneCandidates") String phone,
            @ForAll("codeCandidates") String code,
            @ForAll @LongRange(min = -60_000L, max = 360_000L) long nowOffsetMillis) {

        Instant now = ISSUED_AT.plusMillis(nowOffsetMillis);

        boolean expected = phoneFormatOracle(phone)
                && codeFormatOracle(code)
                && withinValidityOracle(ISSUED_AT, now);

        boolean actual = UserCenterValidators.canBindPhone(phone, code, ISSUED_AT, now);

        assertThat(actual)
                .as("canBindPhone 应当且仅当(手机号11位格式 ∧ 验证码6位数字 ∧ 距发送≤300s)为真；"
                        + "phone=%s code=%s nowOffsetMillis=%d", phone, code, nowOffsetMillis)
                .isEqualTo(expected);
    }

    /**
     * 有效期边界属性：固定合法手机号与合法验证码，仅变动当前时刻偏移（聚焦 300s 边界附近），
     * 断言绑定成立 <b>当且仅当</b> {@code 0 <= 经过毫秒 <= 300000}。
     *
     * <p>偏移范围 [-1000, 301000] ms 精确覆盖：负偏移（时钟回拨，应拒绝）、恰好 0、窗口内、恰好 300000ms
     * （应放行——"未超过"含等于）、300001ms（应拒绝）。</p>
     */
    // Feature: house-rental-platform, Property 1: 手机号绑定校验
    @Property(tries = 400)
    void canBindPhone_withValidInputs_respectsThreeHundredSecondBoundaryExactly(
            @ForAll("validPhones") String phone,
            @ForAll("validCodes") String code,
            @ForAll @LongRange(min = -1_000L, max = 301_000L) long nowOffsetMillis) {

        Instant now = ISSUED_AT.plusMillis(nowOffsetMillis);

        boolean expected = nowOffsetMillis >= 0 && nowOffsetMillis <= VALIDITY_MILLIS;
        boolean actual = UserCenterValidators.canBindPhone(phone, code, ISSUED_AT, now);

        assertThat(actual)
                .as("合法手机号/验证码下，绑定成立 iff 0 <= 经过(%d ms) <= 300000；phone=%s code=%s",
                        nowOffsetMillis, phone, code)
                .isEqualTo(expected);
    }

    /** 仅合法手机号（'1' + 10 位数字）。 */
    @Provide
    Arbitrary<String> validPhones() {
        return Arbitraries.strings().withCharRange('0', '9').ofLength(10).map(s -> "1" + s);
    }

    /** 仅合法验证码（6 位数字）。 */
    @Provide
    Arbitrary<String> validCodes() {
        return Arbitraries.strings().withCharRange('0', '9').ofLength(6);
    }

    // ------------------------------------------------------------------
    // 独立参考实现（oracle）：以手写遍历 / epoch 毫秒差，独立于被测类的正则与 Duration 计算
    // ------------------------------------------------------------------

    /** 手机号格式 oracle：长度恰为 11、首位为 '1'、全为十进制数字。 */
    private static boolean phoneFormatOracle(String phone) {
        if (phone == null || phone.length() != 11) {
            return false;
        }
        if (phone.charAt(0) != '1') {
            return false;
        }
        for (int i = 0; i < 11; i++) {
            char c = phone.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    /** 验证码格式 oracle：长度恰为 6、全为十进制数字。 */
    private static boolean codeFormatOracle(String code) {
        if (code == null || code.length() != 6) {
            return false;
        }
        for (int i = 0; i < 6; i++) {
            char c = code.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    /**
     * 有效期 oracle：基于 epoch 毫秒差（不复用被测类的 {@link Duration} 计算）。
     * {@code now < issuedAt}（时钟回拨）视为无效；经过毫秒 ≤ 300000 视为有效（含等于边界）。
     */
    private static boolean withinValidityOracle(Instant issuedAt, Instant now) {
        long elapsed = now.toEpochMilli() - issuedAt.toEpochMilli();
        return elapsed >= 0 && elapsed <= VALIDITY_MILLIS;
    }
}
