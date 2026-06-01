package com.rental.platform.common.security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 敏感字段可逆加密组件。
 *
 * <p>对承租人手机号、身份证号、银行卡号、真实姓名等敏感字段在持久化存储时进行可逆加密
 * （需求 26.3），校验属性 <b>Property 38（敏感字段加密往返）</b>：密文 ≠ 明文，且
 * {@code decrypt(encrypt(x)) == x}。</p>
 *
 * <h2>算法与格式</h2>
 * <p>采用 <b>AES/GCM/NoPadding</b> 对称认证加密（AEAD）：</p>
 * <ul>
 *   <li>密钥：256 位，由配置项 {@code platform.security.field-key} 经 SHA-256 派生得到，
 *       因此配置值可以是任意长度的口令/密钥串，便于通过环境变量覆盖。</li>
 *   <li>IV（初始化向量）：每次加密随机生成 {@value #IV_LENGTH} 字节，<b>前缀</b>拼接在密文之前，
 *       保证相同明文多次加密得到不同密文（语义安全），但仍可正确解密。</li>
 *   <li>认证标签：{@value #GCM_TAG_BITS} 位，GCM 自带完整性校验，密文被篡改时解密抛异常。</li>
 *   <li>输出布局：{@code [12 字节 IV][密文 + 16 字节认证标签]}，整体可直接存入
 *       {@code VARBINARY(256)} 列（实体层以 {@code byte[]} 承载）。</li>
 * </ul>
 *
 * <h2>密钥来源（需求 26.3 / 27.3）</h2>
 * <p>密钥严格来自配置项 {@code platform.security.field-key}，支持环境变量
 * {@code PLATFORM_FIELD_KEY} 覆盖。代码中内置的 {@link #DEV_DEFAULT_KEY} <b>仅供本地开发与
 * 自动化测试使用</b>，<b>严禁</b>在生产环境沿用，正式部署必须通过环境变量注入独立密钥。</p>
 *
 * <h2>线程安全</h2>
 * <p>本类不持有可变状态（{@link Cipher} 实例方法内创建，{@link SecureRandom} 自身线程安全），
 * 因此作为单例 Spring Bean 在多线程下安全使用。</p>
 */
@Component
public class FieldCipher {

    /** 加密变换名称：AES + GCM 模式 + 无填充（AEAD）。 */
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";

    /** 密钥算法。 */
    private static final String KEY_ALGORITHM = "AES";

    /** GCM 推荐 IV 长度（字节）。 */
    private static final int IV_LENGTH = 12;

    /** GCM 认证标签长度（位）。 */
    private static final int GCM_TAG_BITS = 128;

    /**
     * 开发/测试默认密钥（占位）。
     *
     * <p><b>警告：仅用于本地开发与单元/属性测试，生产环境必须通过
     * {@code platform.security.field-key}（环境变量 {@code PLATFORM_FIELD_KEY}）覆盖。</b></p>
     */
    public static final String DEV_DEFAULT_KEY = "dev-only-insecure-field-key-change-me";

    /** 随机数源（用于生成每次加密的 IV），线程安全。 */
    private final SecureRandom secureRandom = new SecureRandom();

    /** 由配置密钥经 SHA-256 派生的 256 位 AES 密钥。 */
    private final SecretKeySpec keySpec;

    /**
     * 构造加密组件。
     *
     * @param secret 配置密钥串（{@code platform.security.field-key}），不可为空白；
     *               缺省时回退到 {@link #DEV_DEFAULT_KEY}（仅限开发/测试）
     */
    public FieldCipher(
            @Value("${platform.security.field-key:" + DEV_DEFAULT_KEY + "}") String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalArgumentException("加密密钥（platform.security.field-key）不能为空");
        }
        this.keySpec = deriveKey(secret);
    }

    /**
     * 将配置密钥串经 SHA-256 派生为 256 位 AES 密钥。
     *
     * @param secret 配置密钥串
     * @return AES 密钥规格
     */
    private static SecretKeySpec deriveKey(String secret) {
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            byte[] keyBytes = sha256.digest(secret.getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(keyBytes, KEY_ALGORITHM);
        } catch (GeneralSecurityException e) {
            // SHA-256 为 JDK 标准算法，正常环境不会发生
            throw new IllegalStateException("初始化加密密钥失败：缺少 SHA-256 算法", e);
        }
    }

    /**
     * 加密明文，返回可直接存入 {@code VARBINARY} 列的密文字节（含前缀 IV）。
     *
     * @param plaintext 明文，可为 {@code null}（返回 {@code null}，与可空字段语义一致）
     * @return 密文字节（布局 {@code [IV][密文+标签]}）；入参为 {@code null} 时返回 {@code null}
     * @throws IllegalStateException 当底层加密失败（密钥/算法异常）
     */
    public byte[] encrypt(String plaintext) {
        if (plaintext == null) {
            return null;
        }
        try {
            byte[] iv = new byte[IV_LENGTH];
            secureRandom.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] cipherText = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

            // 前缀拼接 IV，便于解密时还原
            byte[] result = new byte[iv.length + cipherText.length];
            System.arraycopy(iv, 0, result, 0, iv.length);
            System.arraycopy(cipherText, 0, result, iv.length, cipherText.length);
            return result;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("敏感字段加密失败", e);
        }
    }

    /**
     * 解密密文字节，还原原始明文。
     *
     * @param cipherBytes 由 {@link #encrypt(String)} 产出的密文字节（含前缀 IV），可为 {@code null}
     * @return 原始明文；入参为 {@code null} 时返回 {@code null}
     * @throws IllegalArgumentException 当密文长度不合法（不足以容纳 IV）
     * @throws IllegalStateException    当解密/认证失败（密文被篡改或密钥不匹配）
     */
    public String decrypt(byte[] cipherBytes) {
        if (cipherBytes == null) {
            return null;
        }
        if (cipherBytes.length <= IV_LENGTH) {
            throw new IllegalArgumentException("密文长度非法：不足以包含 IV");
        }
        try {
            byte[] iv = new byte[IV_LENGTH];
            System.arraycopy(cipherBytes, 0, iv, 0, IV_LENGTH);
            int cipherTextLength = cipherBytes.length - IV_LENGTH;
            byte[] cipherText = new byte[cipherTextLength];
            System.arraycopy(cipherBytes, IV_LENGTH, cipherText, 0, cipherTextLength);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, keySpec, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] plain = cipher.doFinal(cipherText);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("敏感字段解密失败：密文无效或密钥不匹配", e);
        }
    }

    /**
     * 加密明文并以 Base64 字符串形式返回（便于日志排查、跨系统传输或文本列存储）。
     *
     * @param plaintext 明文，可为 {@code null}（返回 {@code null}）
     * @return Base64 编码的密文；入参为 {@code null} 时返回 {@code null}
     */
    public String encryptToBase64(String plaintext) {
        byte[] cipherBytes = encrypt(plaintext);
        return cipherBytes == null ? null : Base64.getEncoder().encodeToString(cipherBytes);
    }

    /**
     * 解密 Base64 编码的密文，还原原始明文。
     *
     * @param base64CipherText 由 {@link #encryptToBase64(String)} 产出的 Base64 密文，可为 {@code null}
     * @return 原始明文；入参为 {@code null} 时返回 {@code null}
     * @throws IllegalArgumentException 当 Base64 解码失败或密文长度非法
     */
    public String decryptFromBase64(String base64CipherText) {
        if (base64CipherText == null) {
            return null;
        }
        byte[] cipherBytes = Base64.getDecoder().decode(base64CipherText);
        return decrypt(cipherBytes);
    }
}
