package com.rental.platform.common.security;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

/**
 * {@link FieldCipher} 示例与边界单元测试。
 *
 * <p>验证加解密往返、密文≠明文、随机 IV 语义安全、Base64 便捷方法、空值与异常边界等具体场景；
 * 全量输入空间的不变量由属性测试任务 3.2（Property 38）覆盖。</p>
 */
class FieldCipherTest {

    private final FieldCipher cipher = new FieldCipher(FieldCipher.DEV_DEFAULT_KEY);

    @Test
    void roundTrip_shouldRecoverPlaintext() {
        String plain = "13812345678";
        byte[] enc = cipher.encrypt(plain);
        assertEquals(plain, cipher.decrypt(enc));
    }

    @Test
    void cipherText_shouldDifferFromPlaintext() {
        String plain = "110101199003078888";
        byte[] enc = cipher.encrypt(plain);
        assertFalse(Arrays.equals(plain.getBytes(StandardCharsets.UTF_8), enc),
                "密文不应等于明文字节");
    }

    @Test
    void encryptSameInputTwice_shouldProduceDifferentCipher_butSamePlaintext() {
        String plain = "6222021234567890123";
        byte[] enc1 = cipher.encrypt(plain);
        byte[] enc2 = cipher.encrypt(plain);
        assertFalse(Arrays.equals(enc1, enc2), "随机 IV 应使两次密文不同（语义安全）");
        assertEquals(plain, cipher.decrypt(enc1));
        assertEquals(plain, cipher.decrypt(enc2));
    }

    @Test
    void emptyString_shouldRoundTrip() {
        byte[] enc = cipher.encrypt("");
        assertNotNull(enc);
        assertEquals("", cipher.decrypt(enc));
    }

    @Test
    void unicodeContent_shouldRoundTrip() {
        String plain = "张三-身份证🪪-测试";
        assertEquals(plain, cipher.decrypt(cipher.encrypt(plain)));
    }

    @Test
    void nullInput_shouldReturnNull() {
        assertNull(cipher.encrypt(null));
        assertNull(cipher.decrypt(null));
        assertNull(cipher.encryptToBase64(null));
        assertNull(cipher.decryptFromBase64(null));
    }

    @Test
    void base64RoundTrip_shouldRecoverPlaintext() {
        String plain = "13900001111";
        String b64 = cipher.encryptToBase64(plain);
        assertEquals(plain, cipher.decryptFromBase64(b64));
    }

    @Test
    void tamperedCipher_shouldFailAuthentication() {
        byte[] enc = cipher.encrypt("sensitive");
        enc[enc.length - 1] ^= 0x01; // 篡改最后一字节（认证标签）
        assertThrows(IllegalStateException.class, () -> cipher.decrypt(enc));
    }

    @Test
    void tooShortCipher_shouldThrow() {
        assertThrows(IllegalArgumentException.class, () -> cipher.decrypt(new byte[]{1, 2, 3}));
    }

    @Test
    void wrongKey_shouldNotDecrypt() {
        FieldCipher other = new FieldCipher("a-completely-different-key");
        byte[] enc = cipher.encrypt("secret-value");
        assertThrows(IllegalStateException.class, () -> other.decrypt(enc));
    }

    @Test
    void sameKey_shouldDecryptAcrossInstances() {
        FieldCipher another = new FieldCipher(FieldCipher.DEV_DEFAULT_KEY);
        byte[] enc = cipher.encrypt("portable");
        assertEquals("portable", another.decrypt(enc));
    }

    @Test
    void blankKey_shouldRejectConstruction() {
        assertThrows(IllegalArgumentException.class, () -> new FieldCipher("   "));
        assertThrows(IllegalArgumentException.class, () -> new FieldCipher(null));
    }

    @Test
    void cipherBytes_shouldBeStorableInVarbinary256() {
        // 18 位身份证加密后长度 = 12(IV) + 18(明文) + 16(标签) = 46 字节，远小于 VARBINARY(256)
        byte[] enc = cipher.encrypt("110101199003078888");
        assertTrue(enc.length <= 256, "密文应可存入 VARBINARY(256)");
    }

    @Test
    void decryptedBytes_matchOriginalEncoding() {
        String plain = "13812345678";
        byte[] enc = cipher.encrypt(plain);
        String decrypted = cipher.decrypt(enc);
        assertArrayEquals(plain.getBytes(StandardCharsets.UTF_8),
                decrypted.getBytes(StandardCharsets.UTF_8));
    }
}
