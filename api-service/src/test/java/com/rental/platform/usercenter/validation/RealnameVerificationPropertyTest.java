package com.rental.platform.usercenter.validation;

import static org.assertj.core.api.Assertions.assertThat;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

import com.rental.platform.usercenter.entity.Tenant;
import com.rental.platform.usercenter.realname.IdentityVerifier;
import com.rental.platform.usercenter.realname.StubIdentityVerifier;

/**
 * 实名认证校验的属性测试（任务 5.3）。
 *
 * <p>对应设计文档正确性属性 <b>Property 3（实名认证校验）</b>，校验需求 1.10 / 1.11：</p>
 * <blockquote>对任意身份证号与姓名输入，UserCenter <b>当且仅当</b>身份证号为 18 位合法格式且与姓名一致时
 * 将账户标记为已实名；否则不标记。</blockquote>
 *
 * <h2>被测逻辑（task 5.1 实名认证实现）</h2>
 * <ul>
 *   <li>{@link UserCenterValidators#canVerifyRealname(String, String)}：实名认证充要判定（格式 + 姓名一致）；</li>
 *   <li>{@link StubIdentityVerifier#isConsistent(String, String)}：身份核验桩实现，委托上述充要判定；</li>
 *   <li>{@link Tenant#getRealnameVerified()}：账户"已实名"标记位——仅当判定为一致时才被置为 {@code true}。</li>
 * </ul>
 *
 * <h2>避免循环论证：独立预言机（oracle）</h2>
 * <p>本测试<b>不</b>调用被测类来推导期望值，而是在测试内独立重实现两条规则作为预言机：</p>
 * <ol>
 *   <li>身份证 18 位合法格式：长度 18、前 17 位为数字、末位为数字或 X，且末位等于按 GB 11643-1999
 *       独立计算出的校验码（{@link #independentCheckChar(String)}）；</li>
 *   <li>姓名一致（平台建模为"姓名非空白且修剪后长度 1–50"）。</li>
 * </ol>
 * <p>随后在覆盖"合法/各类非法"的全量输入空间上断言：被测逻辑的输出 <b>恒等于</b> 独立预言机的输出
 * （即充要关系成立）。若被测实现的权重表、校验码表或姓名规则存在偏差，独立预言机将与之分歧并使测试失败。</p>
 *
 * <p>Validates: Requirements 1.10, 1.11</p>
 */
// Feature: house-rental-platform, Property 3: 实名认证校验——对任意身份证号与姓名输入，UserCenter 当且仅当身份证号为 18 位合法格式且与姓名一致时将账户标记为已实名；否则不标记。
class RealnameVerificationPropertyTest {

    /** 被测身份核验实现（桩，委托 {@link UserCenterValidators#canVerifyRealname}）。无外部依赖，可直接实例化。 */
    private final IdentityVerifier verifier = new StubIdentityVerifier();

    // ==================================================================
    // 独立预言机（与被测代码相互独立的重实现，仅供期望值推导与测试数据构造）
    // ==================================================================

    /** GB 11643-1999 前 17 位加权因子（独立重列）。 */
    private static final int[] ORACLE_WEIGHTS =
            {7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2};

    /** GB 11643-1999 校验码表，下标为 {@code sum % 11}（独立重列）。 */
    private static final char[] ORACLE_CHECK_CODES =
            {'1', '0', 'X', '9', '8', '7', '6', '5', '4', '3', '2'};

    /** 独立计算身份证前 17 位（必须为 17 位数字）对应的合法校验码字符。 */
    private static char independentCheckChar(String first17) {
        int sum = 0;
        for (int i = 0; i < 17; i++) {
            sum += (first17.charAt(i) - '0') * ORACLE_WEIGHTS[i];
        }
        return ORACLE_CHECK_CODES[sum % 11];
    }

    /** 独立判定：身份证号是否为 18 位合法格式（含校验码）。 */
    private static boolean oracleIdCardValid(String idCard) {
        if (idCard == null || idCard.length() != 18) {
            return false;
        }
        for (int i = 0; i < 17; i++) {
            char c = idCard.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        char last = Character.toUpperCase(idCard.charAt(17));
        boolean lastShapeOk = (last >= '0' && last <= '9') || last == 'X';
        if (!lastShapeOk) {
            return false;
        }
        return last == independentCheckChar(idCard.substring(0, 17));
    }

    /** 独立判定：姓名是否一致（平台建模：非空白且修剪后长度 1–50）。 */
    private static boolean oracleNameConsistent(String name) {
        if (name == null) {
            return false;
        }
        int len = name.trim().length();
        return len >= 1 && len <= 50;
    }

    /** 独立判定：账户是否应被标记为已实名（充要条件）。 */
    private static boolean oracleShouldMark(String idCard, String name) {
        return oracleIdCardValid(idCard) && oracleNameConsistent(name);
    }

    // ==================================================================
    // 生成器
    // ==================================================================

    /** 合法的 18 位身份证号：17 位随机数字 + 独立计算出的正确校验码。 */
    @Provide
    Arbitrary<String> validIdCards() {
        return Arbitraries.strings().withCharRange('0', '9').ofLength(17)
                .map(body -> body + independentCheckChar(body));
    }

    /** 合法姓名：修剪后长度 1–50 的非空白串（含可能的首尾空白，用于触发 trim 逻辑）。 */
    @Provide
    Arbitrary<String> validNames() {
        return Arbitraries.strings()
                .withChars("张李王赵刘陈杨黄abcABC ")
                .ofMinLength(1).ofMaxLength(50)
                .filter(s -> !s.trim().isEmpty() && s.trim().length() <= 50);
    }

    /**
     * 混合身份证号：覆盖合法、长度错误、含非数字位、校验码错误、{@code null} 五类，
     * 用于驱动充要关系的全量断言。
     */
    @Provide
    Arbitrary<String> mixedIdCards() {
        // (a) 合法：17 位数字 + 正确校验码
        Arbitrary<String> valid = validIdCards();

        // (b) 长度错误：0–25 位数字串，排除恰好 18 位
        Arbitrary<String> wrongLength = Arbitraries.strings()
                .withCharRange('0', '9').ofMinLength(0).ofMaxLength(25)
                .filter(s -> s.length() != 18);

        // (c) 18 位但前 17 位含非数字（保证格式非法，无论校验码如何）
        Arbitrary<String> nonDigitBody = Combinators.combine(
                Arbitraries.strings().withCharRange('0', '9').ofLength(16),
                Arbitraries.chars().range('a', 'z'),
                Arbitraries.integers().between(0, 16),
                Arbitraries.oneOf(Arbitraries.chars().range('0', '9'), Arbitraries.just('X')))
                .as((digits16, letter, pos, last) -> {
                    StringBuilder sb = new StringBuilder(digits16);
                    sb.insert(pos.intValue(), letter.charValue()); // 插入一个字母 -> 前 17 位含非数字
                    return sb.toString() + last;
                });

        // (d) 形如合法（17 位数字 + 合法字符位）但校验码错误
        Arbitrary<String> wrongCheck = Combinators.combine(
                Arbitraries.strings().withCharRange('0', '9').ofLength(17),
                Arbitraries.integers().between(0, 9))
                .as((body, pick) -> body + pickWrongCheckChar(body, pick));

        return Arbitraries.oneOf(valid, wrongLength, nonDigitBody, wrongCheck).injectNull(0.05);
    }

    /** 从 {'0'–'9','X'} 中确定性地挑选一个不等于正确校验码的字符，制造校验码错误。 */
    private static char pickWrongCheckChar(String body, int pick) {
        char correct = independentCheckChar(body);
        char[] candidates = {'0', '1', '2', '3', '4', '5', '6', '7', '8', '9', 'X'};
        // 在 candidates 中跳过 correct，按 pick 取一个不同字符
        int idx = pick % (candidates.length - 1);
        int seen = 0;
        for (char c : candidates) {
            if (c == correct) {
                continue;
            }
            if (seen == idx) {
                return c;
            }
            seen++;
        }
        // 理论不可达
        return correct == '0' ? '1' : '0';
    }

    /** 混合姓名：覆盖合法、空白、超长（>50）、{@code null} 四类。 */
    @Provide
    Arbitrary<String> mixedNames() {
        Arbitrary<String> valid = validNames();
        Arbitrary<String> blank = Arbitraries.strings().withChars(" \t\n").ofMinLength(0).ofMaxLength(6);
        Arbitrary<String> tooLong = Arbitraries.strings().withCharRange('a', 'z').ofMinLength(51).ofMaxLength(80);
        return Arbitraries.oneOf(valid, blank, tooLong).injectNull(0.05);
    }

    // ==================================================================
    // 属性
    // ==================================================================

    /**
     * 充要关系（核心断言）：对任意混合输入，被测充要判定恒等于独立预言机，
     * 且身份核验桩 {@link IdentityVerifier#isConsistent} 与之一致。
     */
    // Feature: house-rental-platform, Property 3: 实名认证校验
    @Property(tries = 500)
    void canVerifyRealname_equalsIndependentOracle_overFullInputSpace(
            @ForAll("mixedIdCards") String idCard,
            @ForAll("mixedNames") String name) {

        boolean expected = oracleShouldMark(idCard, name);

        assertThat(UserCenterValidators.canVerifyRealname(idCard, name))
                .as("canVerifyRealname 应与独立预言机一致（idCard=%s, name=%s）", idCard, name)
                .isEqualTo(expected);

        assertThat(verifier.isConsistent(idCard, name))
                .as("IdentityVerifier.isConsistent 应与充要判定一致")
                .isEqualTo(expected);
    }

    /**
     * 账户标记位（端到端语义）：当且仅当判定为一致时，{@link Tenant} 的"已实名"标记被置为 {@code true}；
     * 否则保持未实名。直接验证需求 1.10 "标记为已实名" 与 1.11 "不将账户标记为已实名"。
     */
    // Feature: house-rental-platform, Property 3: 实名认证校验
    @Property(tries = 300)
    void tenantMarkedVerified_iff_validIdCardAndConsistentName(
            @ForAll("mixedIdCards") String idCard,
            @ForAll("mixedNames") String name) {

        Tenant tenant = new Tenant();
        tenant.setRealnameVerified(false); // 初始未实名

        // 服务层语义：仅在身份核验一致时才标记为已实名
        if (verifier.isConsistent(idCard, name)) {
            tenant.setRealnameVerified(true);
        }

        boolean expectedMarked = oracleShouldMark(idCard, name);
        assertThat(Boolean.TRUE.equals(tenant.getRealnameVerified()))
                .as("账户应当且仅当 18 位合法身份证且姓名一致时被标记已实名")
                .isEqualTo(expectedMarked);
    }

    /**
     * 充分性（正向）：合法身份证 + 合法姓名 ⇒ 标记已实名。
     */
    // Feature: house-rental-platform, Property 3: 实名认证校验
    @Property(tries = 300)
    void validIdCardAndName_areMarkedVerified(
            @ForAll("validIdCards") String idCard,
            @ForAll("validNames") String name) {

        assertThat(UserCenterValidators.isIdCardFormatValid(idCard)).isTrue();
        assertThat(UserCenterValidators.isRealnameValid(name)).isTrue();
        assertThat(UserCenterValidators.canVerifyRealname(idCard, name)).isTrue();
        assertThat(verifier.isConsistent(idCard, name)).isTrue();
    }

    /**
     * 必要性（反向之一）：身份证非法时，无论姓名是否合法，均不得标记已实名。
     */
    // Feature: house-rental-platform, Property 3: 实名认证校验
    @Property(tries = 300)
    void invalidIdCard_isNeverMarked_regardlessOfName(
            @ForAll("invalidIdCards") String idCard,
            @ForAll("mixedNames") String name) {

        // 前置：该身份证确为非法格式（独立预言机判定）
        assertThat(oracleIdCardValid(idCard)).isFalse();

        assertThat(UserCenterValidators.canVerifyRealname(idCard, name))
                .as("身份证非法时必不标记已实名（idCard=%s）", idCard)
                .isFalse();
        assertThat(verifier.isConsistent(idCard, name)).isFalse();
    }

    /**
     * 必要性（反向之二）：姓名不一致（空白 / 超长 / null）时，即便身份证合法，也不得标记已实名。
     */
    // Feature: house-rental-platform, Property 3: 实名认证校验
    @Property(tries = 300)
    void validIdCardButInconsistentName_isNeverMarked(
            @ForAll("validIdCards") String idCard,
            @ForAll("inconsistentNames") String name) {

        // 前置：身份证合法，但姓名不一致
        assertThat(oracleIdCardValid(idCard)).isTrue();
        assertThat(oracleNameConsistent(name)).isFalse();

        assertThat(UserCenterValidators.canVerifyRealname(idCard, name))
                .as("姓名不一致时必不标记已实名（name=%s）", name)
                .isFalse();
        assertThat(verifier.isConsistent(idCard, name)).isFalse();
    }

    // ------------------------------------------------------------------
    // 反向用例的专用生成器
    // ------------------------------------------------------------------

    /** 仅产出"非法身份证号"的生成器（从 {@link #mixedIdCards()} 过滤掉合法者）。 */
    @Provide
    Arbitrary<String> invalidIdCards() {
        return mixedIdCards().filter(id -> !oracleIdCardValid(id));
    }

    /** 仅产出"不一致姓名"（空白 / 超长 / null）的生成器。 */
    @Provide
    Arbitrary<String> inconsistentNames() {
        Arbitrary<String> blank = Arbitraries.strings().withChars(" \t\n").ofMinLength(0).ofMaxLength(6);
        Arbitrary<String> tooLong = Arbitraries.strings().withCharRange('a', 'z').ofMinLength(51).ofMaxLength(80);
        return Arbitraries.oneOf(blank, tooLong).injectNull(0.1).filter(n -> !oracleNameConsistent(n));
    }
}
