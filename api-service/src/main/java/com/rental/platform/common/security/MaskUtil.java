package com.rental.platform.common.security;

/**
 * 敏感字段脱敏（掩码）工具。
 *
 * <p>当敏感字段向前端展示或经接口返回时，按需求 26.4 执行脱敏：手机号仅保留前 3 位与后 4 位、
 * 身份证号仅保留前 1 位与后 1 位，其余字符以掩码字符 {@value #MASK_CHAR} 替代。校验属性
 * <b>Property 39（敏感字段脱敏规则）</b>：脱敏输出长度与原值长度严格一致，且保留位的位置与原值对应。</p>
 *
 * <h2>边界行为（明确约定）</h2>
 * <ul>
 *   <li>{@code null} 入参返回 {@code null}；空串返回空串（长度不变恒等式天然成立）。</li>
 *   <li>当字符串长度 <b>不足以</b>容纳"保留前缀 + 保留后缀"（即 {@code length <= keepPrefix + keepSuffix}）时，
 *       为避免泄露（短串中保留前后缀会暴露全部或大部分内容），<b>整串掩码</b>（每个字符替换为掩码字符）。
 *       此举仍满足"输出长度 == 原值长度"这一核心不变量。</li>
 *   <li>正常长度（如 11 位手机号、18 位身份证）时，前缀与后缀原样保留，中间部分逐字符替换为掩码字符。</li>
 * </ul>
 *
 * <p>本类为不可实例化的工具类，所有方法均为静态方法且线程安全。</p>
 */
public final class MaskUtil {

    /** 掩码字符。 */
    public static final char MASK_CHAR = '*';

    /** 手机号保留前缀位数。 */
    public static final int PHONE_KEEP_PREFIX = 3;

    /** 手机号保留后缀位数。 */
    public static final int PHONE_KEEP_SUFFIX = 4;

    /** 身份证号保留前缀位数。 */
    public static final int ID_CARD_KEEP_PREFIX = 1;

    /** 身份证号保留后缀位数。 */
    public static final int ID_CARD_KEEP_SUFFIX = 1;

    private MaskUtil() {
        throw new AssertionError("工具类禁止实例化");
    }

    /**
     * 手机号脱敏：保留前 3 位与后 4 位，中间以掩码字符替代，输出长度与原值一致。
     *
     * <p>例：{@code 13812345678 -> 138****5678}。</p>
     *
     * @param phone 手机号明文，允许为 {@code null}
     * @return 脱敏后的手机号；入参为 {@code null} 返回 {@code null}
     */
    public static String maskPhone(String phone) {
        return mask(phone, PHONE_KEEP_PREFIX, PHONE_KEEP_SUFFIX, MASK_CHAR);
    }

    /**
     * 身份证号脱敏：保留前 1 位与后 1 位，中间以掩码字符替代，输出长度与原值一致。
     *
     * <p>例：{@code 110101199003078888 -> 1****************8}。</p>
     *
     * @param idCard 身份证号明文，允许为 {@code null}
     * @return 脱敏后的身份证号；入参为 {@code null} 返回 {@code null}
     */
    public static String maskIdCard(String idCard) {
        return mask(idCard, ID_CARD_KEEP_PREFIX, ID_CARD_KEEP_SUFFIX, MASK_CHAR);
    }

    /**
     * 通用脱敏：保留指定的前缀与后缀位数，其余字符以掩码字符替代，输出长度与原值严格一致。
     *
     * @param value      原始值，允许为 {@code null}（返回 {@code null}）
     * @param keepPrefix 保留的前缀长度，需 ≥ 0
     * @param keepSuffix 保留的后缀长度，需 ≥ 0
     * @param maskChar   掩码字符
     * @return 脱敏后的字符串，长度与 {@code value} 一致
     * @throws IllegalArgumentException 当 {@code keepPrefix} 或 {@code keepSuffix} 为负
     */
    public static String mask(String value, int keepPrefix, int keepSuffix, char maskChar) {
        if (keepPrefix < 0 || keepSuffix < 0) {
            throw new IllegalArgumentException("保留前缀/后缀长度不能为负");
        }
        if (value == null) {
            return null;
        }
        int length = value.length();
        if (length == 0) {
            return value;
        }
        // 长度不足以同时容纳前后缀时，整串掩码以避免泄露（仍保持长度不变）
        if (length <= keepPrefix + keepSuffix) {
            return repeat(maskChar, length);
        }
        StringBuilder sb = new StringBuilder(length);
        sb.append(value, 0, keepPrefix);
        sb.append(repeat(maskChar, length - keepPrefix - keepSuffix));
        sb.append(value, length - keepSuffix, length);
        return sb.toString();
    }

    /**
     * 生成由指定字符重复 {@code count} 次组成的字符串。
     *
     * @param ch    重复字符
     * @param count 重复次数（需 ≥ 0）
     * @return 重复字符串
     */
    private static String repeat(char ch, int count) {
        char[] chars = new char[count];
        java.util.Arrays.fill(chars, ch);
        return new String(chars);
    }
}
