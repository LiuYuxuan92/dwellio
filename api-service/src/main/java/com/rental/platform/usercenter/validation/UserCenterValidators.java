package com.rental.platform.usercenter.validation;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * 用户中心纯校验工具（无状态、确定性、可被属性测试驱动）。
 *
 * <p>本类集中承载用户中心三类核心校验逻辑，全部以<b>纯静态方法</b>实现，不依赖数据库、Redis 或
 * Spring 容器，便于属性测试（任务 5.2 / Property 1、任务 5.3 / Property 3）以海量随机输入驱动断言：</p>
 *
 * <ul>
 *   <li><b>手机号绑定</b>（需求 1.3/1.4）：手机号 11 位格式、验证码 6 位数字、距发送时刻 ≤ 300 秒；</li>
 *   <li><b>实名认证</b>（需求 1.10/1.11）：身份证 18 位合法格式（含校验码）且与姓名一致；</li>
 *   <li><b>资料更新</b>（需求 1.6）：昵称 1–20 字符、头像 ≤ 5MB、联系方式 11 位手机号格式。</li>
 * </ul>
 *
 * <h2>Property 1（手机号绑定校验）对应入口</h2>
 * <p>{@link #canBindPhone(String, String, Instant, Instant)} 实现"当且仅当 11 位手机号 + 6 位数字验证码 +
 * 距发送时刻 ≤ 300 秒"这一充要判定；其三个合取项分别由 {@link #isPhoneFormatValid(String)}、
 * {@link #isSmsCodeFormatValid(String)} 与 {@link #isCodeWithinValidity(Instant, Instant)} 提供。
 * 提交验证码与已发送验证码是否一致（"验证码错误"，需求 1.4）属于服务层的状态比对，不在本纯函数判定范围内。</p>
 *
 * <h2>Property 3（实名认证校验）对应入口</h2>
 * <p>{@link #canVerifyRealname(String, String)} 实现"当且仅当身份证为 18 位合法格式且与姓名一致"这一充要判定。
 * 由于平台无外部身份核验 API，"与姓名一致"在本设计中建模为"姓名非空白且长度合法"（见
 * {@link com.rental.platform.usercenter.realname.IdentityVerifier} 的约定）；真实的姓名-证件一致性核验由
 * {@code IdentityVerifier} 实现承担，本纯函数提供格式与姓名的前置充要条件。</p>
 *
 * <p>本类为不可实例化的工具类，所有方法线程安全。</p>
 */
public final class UserCenterValidators {

    /** 中国大陆手机号格式：以 1 开头的 11 位数字。 */
    public static final Pattern PHONE_PATTERN = Pattern.compile("^1\\d{10}$");

    /** 短信验证码格式：6 位数字。 */
    public static final Pattern SMS_CODE_PATTERN = Pattern.compile("^\\d{6}$");

    /** 验证码有效期：自发送时刻起 300 秒（需求 1.4）。 */
    public static final Duration CODE_VALIDITY = Duration.ofSeconds(300);

    /** 昵称最小长度（字符，需求 1.6）。 */
    public static final int NICKNAME_MIN_LENGTH = 1;

    /** 昵称最大长度（字符，需求 1.6）。 */
    public static final int NICKNAME_MAX_LENGTH = 20;

    /** 头像最大字节数：5 MB（需求 1.6）。 */
    public static final long MAX_AVATAR_BYTES = 5L * 1024 * 1024;

    /** 真实姓名最小长度（字符）。 */
    public static final int REALNAME_MIN_LENGTH = 1;

    /** 真实姓名最大长度（字符）。 */
    public static final int REALNAME_MAX_LENGTH = 50;

    /** 身份证号长度（18 位）。 */
    public static final int ID_CARD_LENGTH = 18;

    /**
     * 18 位身份证号格式正则：前 17 位数字 + 末位为数字或 X/x（校验码由
     * {@link #isIdCardChecksumValid(String)} 另行校验）。
     */
    private static final Pattern ID_CARD_PATTERN = Pattern.compile("^\\d{17}[0-9Xx]$");

    /** GB 11643-1999 身份证校验码各位加权因子（对应前 17 位）。 */
    private static final int[] ID_CARD_WEIGHTS =
            {7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2};

    /** GB 11643-1999 校验码映射：下标为 {@code sum % 11}，值为对应校验码字符。 */
    private static final char[] ID_CARD_CHECK_CODES =
            {'1', '0', 'X', '9', '8', '7', '6', '5', '4', '3', '2'};

    private UserCenterValidators() {
        throw new AssertionError("工具类禁止实例化");
    }

    // ------------------------------------------------------------------
    // 手机号绑定（需求 1.3/1.4，Property 1）
    // ------------------------------------------------------------------

    /**
     * 校验手机号是否符合中国大陆 11 位格式（以 1 开头的 11 位数字）。
     *
     * @param phone 手机号，允许为 {@code null}
     * @return 符合格式返回 {@code true}；{@code null} 或不符合返回 {@code false}
     */
    public static boolean isPhoneFormatValid(String phone) {
        return phone != null && PHONE_PATTERN.matcher(phone).matches();
    }

    /**
     * 校验短信验证码是否为 6 位数字。
     *
     * @param code 验证码，允许为 {@code null}
     * @return 为 6 位数字返回 {@code true}；{@code null} 或不符合返回 {@code false}
     */
    public static boolean isSmsCodeFormatValid(String code) {
        return code != null && SMS_CODE_PATTERN.matcher(code).matches();
    }

    /**
     * 校验验证码是否仍在有效期内：自发送时刻起未超过 {@value #CODE_VALIDITY} 秒（需求 1.4）。
     *
     * <p>边界约定：</p>
     * <ul>
     *   <li>{@code now} 早于 {@code issuedAt}（时钟回拨/非法输入）→ 视为无效（{@code false}）；</li>
     *   <li>{@code now == issuedAt + 300s} 恰好 300 秒 → 仍有效（{@code true}，"超过"才失效）；</li>
     *   <li>{@code now > issuedAt + 300s} → 无效（{@code false}）。</li>
     * </ul>
     *
     * @param issuedAt 验证码发送时刻，不能为 {@code null}
     * @param now      当前时刻，不能为 {@code null}
     * @return 在有效期内返回 {@code true}
     */
    public static boolean isCodeWithinValidity(Instant issuedAt, Instant now) {
        Objects.requireNonNull(issuedAt, "issuedAt 不能为空");
        Objects.requireNonNull(now, "now 不能为空");
        if (now.isBefore(issuedAt)) {
            return false;
        }
        long elapsedMillis = Duration.between(issuedAt, now).toMillis();
        return elapsedMillis <= CODE_VALIDITY.toMillis();
    }

    /**
     * 手机号绑定<b>充要判定</b>（Property 1）：当且仅当手机号符合 11 位格式、验证码为 6 位数字，
     * 且距其发送时刻未超过 300 秒时返回 {@code true}。
     *
     * <p>说明：本判定刻画绑定<b>输入</b>的可接受性；提交验证码与已下发验证码是否一致由服务层比对
     * （需求 1.4 的"验证码错误"分支），不在此纯函数范围内。</p>
     *
     * @param phone    提交的手机号
     * @param code     提交的验证码
     * @param issuedAt 验证码发送时刻，不能为 {@code null}
     * @param now      当前时刻，不能为 {@code null}
     * @return 三项条件全部满足返回 {@code true}，否则 {@code false}
     */
    public static boolean canBindPhone(String phone, String code, Instant issuedAt, Instant now) {
        return isPhoneFormatValid(phone)
                && isSmsCodeFormatValid(code)
                && isCodeWithinValidity(issuedAt, now);
    }

    // ------------------------------------------------------------------
    // 实名认证（需求 1.10/1.11，Property 3）
    // ------------------------------------------------------------------

    /**
     * 校验身份证号是否为 18 位合法格式：前 17 位数字 + 合法校验码（末位数字或 X）。
     *
     * @param idCard 身份证号，允许为 {@code null}
     * @return 18 位且格式与校验码均合法返回 {@code true}
     */
    public static boolean isIdCardFormatValid(String idCard) {
        if (idCard == null || idCard.length() != ID_CARD_LENGTH) {
            return false;
        }
        if (!ID_CARD_PATTERN.matcher(idCard).matches()) {
            return false;
        }
        return isIdCardChecksumValid(idCard);
    }

    /**
     * 按 GB 11643-1999 校验身份证号末位校验码是否正确。
     *
     * @param idCard 18 位身份证号（调用前应已通过基本格式校验）
     * @return 校验码正确返回 {@code true}
     */
    public static boolean isIdCardChecksumValid(String idCard) {
        if (idCard == null || idCard.length() != ID_CARD_LENGTH) {
            return false;
        }
        char expected = computeIdCardCheckDigit(idCard.substring(0, 17));
        char actual = Character.toUpperCase(idCard.charAt(17));
        return expected == actual;
    }

    /**
     * 计算身份证前 17 位对应的校验码字符（GB 11643-1999），便于测试构造合法身份证号。
     *
     * @param first17 身份证前 17 位，必须为 17 位数字
     * @return 校验码字符（{@code '0'–'9'} 或 {@code 'X'}）
     * @throws IllegalArgumentException 当入参不是 17 位数字时
     */
    public static char computeIdCardCheckDigit(String first17) {
        if (first17 == null || first17.length() != 17) {
            throw new IllegalArgumentException("身份证前 17 位必须为 17 个字符");
        }
        int sum = 0;
        for (int i = 0; i < 17; i++) {
            char c = first17.charAt(i);
            if (c < '0' || c > '9') {
                throw new IllegalArgumentException("身份证前 17 位必须均为数字");
            }
            sum += (c - '0') * ID_CARD_WEIGHTS[i];
        }
        return ID_CARD_CHECK_CODES[sum % 11];
    }

    /**
     * 校验真实姓名是否合法：非空白且长度在 {@value #REALNAME_MIN_LENGTH}–{@value #REALNAME_MAX_LENGTH} 字符。
     *
     * @param name 姓名，允许为 {@code null}
     * @return 合法返回 {@code true}
     */
    public static boolean isRealnameValid(String name) {
        if (name == null) {
            return false;
        }
        String trimmed = name.trim();
        int length = trimmed.length();
        return length >= REALNAME_MIN_LENGTH && length <= REALNAME_MAX_LENGTH;
    }

    /**
     * 实名认证<b>充要判定</b>（Property 3）：当且仅当身份证号为 18 位合法格式且与姓名一致时返回 {@code true}。
     *
     * <p>"与姓名一致"在本平台建模为"姓名非空白且长度合法"（无外部身份核验 API，见
     * {@link com.rental.platform.usercenter.realname.IdentityVerifier} 的约定）。</p>
     *
     * @param idCard 身份证号
     * @param name   姓名
     * @return 身份证格式合法且姓名合法返回 {@code true}，否则 {@code false}
     */
    public static boolean canVerifyRealname(String idCard, String name) {
        return isIdCardFormatValid(idCard) && isRealnameValid(name);
    }

    // ------------------------------------------------------------------
    // 资料更新（需求 1.6）
    // ------------------------------------------------------------------

    /**
     * 校验昵称长度是否在 {@value #NICKNAME_MIN_LENGTH}–{@value #NICKNAME_MAX_LENGTH} 字符（需求 1.6）。
     *
     * @param nickname 昵称，允许为 {@code null}
     * @return 长度合法返回 {@code true}
     */
    public static boolean isNicknameValid(String nickname) {
        if (nickname == null) {
            return false;
        }
        int length = nickname.length();
        return length >= NICKNAME_MIN_LENGTH && length <= NICKNAME_MAX_LENGTH;
    }

    /**
     * 校验头像大小是否不超过 5 MB（需求 1.6）。
     *
     * @param sizeBytes 头像字节数（{@code >= 0}）
     * @return 不超过 {@value #MAX_AVATAR_BYTES} 字节返回 {@code true}
     */
    public static boolean isAvatarSizeValid(long sizeBytes) {
        return sizeBytes >= 0 && sizeBytes <= MAX_AVATAR_BYTES;
    }
}
