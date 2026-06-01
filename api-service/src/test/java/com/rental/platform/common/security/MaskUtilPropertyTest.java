package com.rental.platform.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * {@link MaskUtil} 的属性测试：敏感字段脱敏规则。
 *
 * <p>对应设计文档正确性属性 <b>Property 39（敏感字段脱敏规则）</b>，校验需求 26.4：手机号仅保留
 * 前 3 位与后 4 位、身份证号仅保留前 1 位与后 1 位，其余字符以掩码字符替代，且脱敏输出长度与原值
 * 长度严格一致。</p>
 *
 * <p>本测试在全量输入空间上断言以下不变量，与 {@link MaskUtilTest} 中的示例/边界单元测试互补：</p>
 * <ol>
 *   <li><b>长度不变</b>（核心不变量）：对任意输入，{@code output.length() == input.length()}。</li>
 *   <li><b>正常长度</b>（{@code length > keepPrefix + keepSuffix}）：保留的前缀与原值前 {@code keepPrefix}
 *       字符逐位相等、保留的后缀与原值后 {@code keepSuffix} 字符逐位相等，中间全部为掩码字符。</li>
 *   <li><b>短串</b>（{@code length <= keepPrefix + keepSuffix}）：整串掩码（每字符均为掩码字符），长度仍保留。</li>
 * </ol>
 *
 * <p>Validates: Requirements 26.4</p>
 */
// Feature: house-rental-platform, Property 39: 敏感字段脱敏规则——对任意手机号或身份证号，脱敏后的输出对手机号仅保留前 3 位与后 4 位、对身份证号仅保留前 1 位与后 1 位，其余字符以掩码字符替代，且输出长度与原值长度一致。
class MaskUtilPropertyTest {

    // ------------------------------------------------------------------
    // 生成器
    // ------------------------------------------------------------------

    /** 标准 11 位手机号：纯数字（数字永不等于掩码字符 '*'，便于区分保留位与掩码位）。 */
    @Provide
    Arbitrary<String> phones() {
        return Arbitraries.strings().withCharRange('0', '9').ofLength(11);
    }

    /** 随机长度数字串（0–20 位）：覆盖空串、短于保留窗口、恰好等于窗口、远大于窗口等边界。 */
    @Provide
    Arbitrary<String> digitStrings() {
        return Arbitraries.strings().withCharRange('0', '9').ofMinLength(0).ofMaxLength(20);
    }

    /** 标准 18 位身份证号：17 位数字 + 末位为数字或 'X'。 */
    @Provide
    Arbitrary<String> idCards() {
        Arbitrary<String> body = Arbitraries.strings().withCharRange('0', '9').ofLength(17);
        Arbitrary<Character> checkDigit = Arbitraries.oneOf(
                Arbitraries.chars().range('0', '9'),
                Arbitraries.just('X'));
        return Combinators.combine(body, checkDigit).as((b, c) -> b + c);
    }

    /** 通用脱敏的字母串（a–z / A–Z）：刻意排除掩码字符，使保留位可与掩码位严格区分。 */
    @Provide
    Arbitrary<String> genericValues() {
        return Arbitraries.strings()
                .withCharRange('a', 'z')
                .withCharRange('A', 'Z')
                .ofMinLength(0)
                .ofMaxLength(30);
    }

    /** 掩码字符：取不会出现在上述字母/数字字母表中的符号，避免与保留位混淆。 */
    @Provide
    Arbitrary<Character> maskChars() {
        return Arbitraries.of('*', '#', '@', '?');
    }

    /** 保留前缀/后缀位数：0–5。 */
    @Provide
    Arbitrary<Integer> keeps() {
        return Arbitraries.integers().between(0, 5);
    }

    // ------------------------------------------------------------------
    // 属性
    // ------------------------------------------------------------------

    // Feature: house-rental-platform, Property 39: 敏感字段脱敏规则
    @Property(tries = 200)
    void maskPhone_standardElevenDigits_keepsPrefix3Suffix4_lengthUnchanged(@ForAll("phones") String phone) {
        String masked = MaskUtil.maskPhone(phone);

        assertMaskInvariant(phone, masked,
                MaskUtil.PHONE_KEEP_PREFIX, MaskUtil.PHONE_KEEP_SUFFIX, MaskUtil.MASK_CHAR);

        // 11 位为正常长度（11 > 3 + 4），可对脱敏结果做精确断言：前3 + "****" + 后4。
        String expected = phone.substring(0, 3) + "****" + phone.substring(7);
        assertThat(masked).isEqualTo(expected);
    }

    // Feature: house-rental-platform, Property 39: 敏感字段脱敏规则
    @Property(tries = 200)
    void maskPhone_arbitraryLengthDigits_satisfiesMaskInvariant(@ForAll("digitStrings") String value) {
        String masked = MaskUtil.maskPhone(value);
        assertMaskInvariant(value, masked,
                MaskUtil.PHONE_KEEP_PREFIX, MaskUtil.PHONE_KEEP_SUFFIX, MaskUtil.MASK_CHAR);
    }

    // Feature: house-rental-platform, Property 39: 敏感字段脱敏规则
    @Property(tries = 200)
    void maskIdCard_standardEighteenChars_keepsPrefix1Suffix1_lengthUnchanged(@ForAll("idCards") String idCard) {
        String masked = MaskUtil.maskIdCard(idCard);

        assertMaskInvariant(idCard, masked,
                MaskUtil.ID_CARD_KEEP_PREFIX, MaskUtil.ID_CARD_KEEP_SUFFIX, MaskUtil.MASK_CHAR);

        // 18 位为正常长度（18 > 1 + 1），保留首位与末位，中间 16 位全掩码。
        String expected = idCard.charAt(0)
                + "*".repeat(idCard.length() - 2)
                + idCard.charAt(idCard.length() - 1);
        assertThat(masked).isEqualTo(expected);
    }

    // Feature: house-rental-platform, Property 39: 敏感字段脱敏规则
    @Property(tries = 200)
    void maskIdCard_arbitraryLengthDigits_satisfiesMaskInvariant(@ForAll("digitStrings") String value) {
        String masked = MaskUtil.maskIdCard(value);
        assertMaskInvariant(value, masked,
                MaskUtil.ID_CARD_KEEP_PREFIX, MaskUtil.ID_CARD_KEEP_SUFFIX, MaskUtil.MASK_CHAR);
    }

    // Feature: house-rental-platform, Property 39: 敏感字段脱敏规则
    @Property(tries = 200)
    void genericMask_arbitraryValueKeepsAndMaskChar_satisfiesMaskInvariant(
            @ForAll("genericValues") String value,
            @ForAll("keeps") int keepPrefix,
            @ForAll("keeps") int keepSuffix,
            @ForAll("maskChars") char maskChar) {

        String masked = MaskUtil.mask(value, keepPrefix, keepSuffix, maskChar);
        assertMaskInvariant(value, masked, keepPrefix, keepSuffix, maskChar);
    }

    // ------------------------------------------------------------------
    // 共享断言：Property 39 的脱敏不变量
    // ------------------------------------------------------------------

    /**
     * 断言脱敏输出满足 Property 39 的全部不变量。
     *
     * @param input      原始输入（非 {@code null}）
     * @param output     脱敏输出
     * @param keepPrefix 保留前缀位数
     * @param keepSuffix 保留后缀位数
     * @param maskChar   掩码字符
     */
    private static void assertMaskInvariant(String input, String output,
                                            int keepPrefix, int keepSuffix, char maskChar) {
        // (1) 核心不变量：输出长度与输入长度一致。
        assertThat(output).hasSameSizeAs(input);

        int length = input.length();
        if (length <= keepPrefix + keepSuffix) {
            // (3) 短串：整串掩码——每个字符均为掩码字符（空串时向量成立）。
            for (int i = 0; i < length; i++) {
                assertThat(output.charAt(i))
                        .as("短串第 %d 位应为掩码字符", i)
                        .isEqualTo(maskChar);
            }
            return;
        }

        // (2) 正常长度：保留前缀与原值前 keepPrefix 位逐位相等。
        for (int i = 0; i < keepPrefix; i++) {
            assertThat(output.charAt(i))
                    .as("前缀第 %d 位应保留原值", i)
                    .isEqualTo(input.charAt(i));
        }
        // 中间部分全部为掩码字符。
        for (int i = keepPrefix; i < length - keepSuffix; i++) {
            assertThat(output.charAt(i))
                    .as("中间第 %d 位应为掩码字符", i)
                    .isEqualTo(maskChar);
        }
        // 保留后缀与原值后 keepSuffix 位逐位相等。
        for (int i = length - keepSuffix; i < length; i++) {
            assertThat(output.charAt(i))
                    .as("后缀第 %d 位应保留原值", i)
                    .isEqualTo(input.charAt(i));
        }
    }
}
