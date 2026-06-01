package com.rental.platform.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Example;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * {@link FieldCipher} 加解密往返的属性测试。
 *
 * <p>对应设计文档正确性属性 <b>Property 38：敏感字段加密往返</b>，校验需求 <b>26.3</b>
 * （承租人手机号、身份证号、银行卡号等敏感字段在持久化存储时进行可逆加密存储）。属性包含两点：</p>
 * <ol>
 *   <li><b>密文 ≠ 明文</b>：持久化的密文字节不等于原始 UTF-8 明文字节；</li>
 *   <li><b>往返可还原</b>：{@code decrypt(encrypt(x)) == x}。</li>
 * </ol>
 *
 * <h2>生成器输入空间说明</h2>
 * <p>{@link FieldCipher} 通过 {@code plaintext.getBytes(UTF_8)} 编码、{@code new String(bytes, UTF_8)}
 * 解码完成加解密往返。<b>含未配对 UTF-16 代理项（lone surrogate）</b>的字符串在 UTF-8 编码往返中会被
 * 替换字符（U+FFFD/{@code '?'}）取代而无法还原——这是 Unicode 编码本身的限制，而非加密组件缺陷；
 * 且需求 26.3 约束的对象是<b>格式良好的敏感字段值</b>（手机号、身份证号、银行卡号、姓名等）。
 * 因此生成器约束在<b>格式良好</b>的码点空间内，覆盖：ASCII 可打印符号、拉丁扩展、CJK 汉字、
 * Emoji（合法代理对）、纯数字（手机/身份证/银行卡长度）、特殊字符（SQL/XSS 特征串）、空串与超长串。</p>
 *
 * <h2>"密文 ≠ 明文" 对空串同样成立</h2>
 * <p>即便明文为空串（UTF-8 字节长度为 0），AES/GCM 仍会输出 {@code [12 字节 IV] + [16 字节认证标签]}
 * 共 28 字节的密文，故密文与（空的）明文字节天然不等；属性对全部非空与空串输入一致成立。</p>
 */
class FieldCipherRoundTripPropertyTest {

    /** 使用开发/测试默认密钥直接构造（无 Spring 容器）。 */
    private final FieldCipher cipher = new FieldCipher(FieldCipher.DEV_DEFAULT_KEY);

    /**
     * 敏感字段明文生成器：覆盖格式良好的多类输入空间。
     *
     * <ul>
     *   <li>ASCII 可打印串（含特殊字符）；</li>
     *   <li>拉丁扩展 + CJK 汉字（覆盖 Unicode/中文姓名）；</li>
     *   <li>Emoji（合法代理对，验证 BMP 外码点往返）；</li>
     *   <li>手机号（11 位）、身份证号（18 位，末位可为 X）、银行卡号（16–19 位）等数字串；</li>
     *   <li>固定特殊字符串（SQL/XSS 特征、含空白/制表/换行）；</li>
     *   <li>空串；</li>
     *   <li>超长串（≥1000 字符）。</li>
     * </ul>
     */
    @Provide
    Arbitrary<String> sensitiveValues() {
        // ASCII 可打印（含 ! " # $ % 等特殊字符），0–120 长度
        Arbitrary<String> ascii = Arbitraries.strings().ascii().ofMaxLength(120);

        // 拉丁扩展 + CJK 汉字（覆盖中文姓名等），1–80 长度
        Arbitrary<String> cjkLatin = Arbitraries.strings()
                .withCharRange('\u0020', '\u007E')
                .withCharRange('\u00A1', '\u024F')
                .withCharRange('\u4E00', '\u9FA5')
                .ofMinLength(1)
                .ofMaxLength(80);

        // 手机号：11 位纯数字
        Arbitrary<String> phones = Arbitraries.strings().numeric().ofLength(11);

        // 身份证号：18 位，前 17 位数字 + 末位数字或 X（简化为 18 位 [0-9X] 串）
        Arbitrary<String> idCards = Arbitraries.strings()
                .withChars("0123456789X".toCharArray())
                .ofLength(18);

        // 银行卡号：16–19 位纯数字
        Arbitrary<String> bankCards = Arbitraries.strings().numeric().ofMinLength(16).ofMaxLength(19);

        // 固定特殊/边界字符串（Emoji、SQL/XSS 特征、空白与控制字符、空串）
        Arbitrary<String> specials = Arbitraries.of(
                "",
                " ",
                "   ",
                "a\tb\nc\r",
                "张三",
                "李四-王五·赵六",
                "name@example.com",
                "P@ssw0rd!#$%^&*()_+-={}[]|\\:;\"'<>,.?/",
                "'; DROP TABLE tenant; --",
                "<script>alert('xss')</script>",
                "🪪🔐😀中文混合abc123",
                "110101199003078888");

        // 超长串：≥1000 字符的数字串（覆盖长字段边界）
        Arbitrary<String> longDigits = Arbitraries.strings().numeric().ofMinLength(1000).ofMaxLength(2000);

        return Arbitraries.oneOf(ascii, cjkLatin, phones, idCards, bankCards, specials, longDigits);
    }

    // Feature: house-rental-platform, Property 38: 敏感字段加密往返——对任意 敏感字段明文值，持久化存储的密文不等于明文，且对密文解密可还原得到原始明文（decrypt(encrypt(x)) == x）。
    @Property(tries = 200)
    void encryptDecrypt_roundTrips_andCipherTextDiffersFromPlaintext(
            @ForAll("sensitiveValues") String plaintext) {

        byte[] cipherBytes = cipher.encrypt(plaintext);
        byte[] rawPlainBytes = plaintext.getBytes(StandardCharsets.UTF_8);

        // (1) 密文 ≠ 明文：持久化密文字节不等于原始 UTF-8 明文字节（空串亦因 IV+标签而成立）。
        assertThat(Arrays.equals(cipherBytes, rawPlainBytes))
                .as("密文字节不应等于明文 UTF-8 字节")
                .isFalse();

        // (2) 往返可还原：decrypt(encrypt(x)) == x。
        assertThat(cipher.decrypt(cipherBytes))
                .as("解密应还原原始明文")
                .isEqualTo(plaintext);
    }

    // ---------------------------------------------------------------------
    // 契约边界示例（补充属性测试，固定 null / 空串 这两种文档化的特殊取值）
    // ---------------------------------------------------------------------

    /** 契约：明文为 {@code null} 时，加密返回 {@code null}、解密 {@code null} 仍返回 {@code null}。 */
    @Example
    void nullPlaintext_encryptsAndDecryptsToNull() {
        assertThat(cipher.encrypt(null)).isNull();
        assertThat(cipher.decrypt(null)).isNull();
    }

    /** 契约：空串可正常往返；其密文非空（IV + 认证标签）且不等于（空的）明文字节。 */
    @Example
    void emptyString_roundTripsAndCipherTextIsNonEmpty() {
        byte[] cipherBytes = cipher.encrypt("");
        assertThat(cipherBytes).isNotNull();
        assertThat(cipherBytes.length).isGreaterThan(0);
        assertThat(Arrays.equals(cipherBytes, "".getBytes(StandardCharsets.UTF_8))).isFalse();
        assertThat(cipher.decrypt(cipherBytes)).isEqualTo("");
    }
}
