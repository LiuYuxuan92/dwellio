package com.rental.platform.common.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/**
 * {@link MaskUtil} 示例与边界单元测试。
 *
 * <p>验证手机号（前 3 后 4）、身份证号（前 1 后 1）的脱敏规则、长度不变恒等式、短串整串掩码、
 * 空值与非法参数等具体场景；全量输入空间的不变量由属性测试任务 3.3（Property 39）覆盖。</p>
 */
class MaskUtilTest {

    @Test
    void maskPhone_standardElevenDigits() {
        assertEquals("138****5678", MaskUtil.maskPhone("13812345678"));
    }

    @Test
    void maskPhone_preservesLength() {
        String phone = "13812345678";
        assertEquals(phone.length(), MaskUtil.maskPhone(phone).length());
    }

    @Test
    void maskIdCard_standardEighteenChars() {
        assertEquals("1****************8", MaskUtil.maskIdCard("110101199003078888"));
    }

    @Test
    void maskIdCard_preservesLength() {
        String idCard = "11010119900307888X";
        assertEquals(idCard.length(), MaskUtil.maskIdCard(idCard).length());
    }

    @Test
    void maskIdCard_keepsFirstAndLastChar() {
        String masked = MaskUtil.maskIdCard("11010119900307888X");
        assertEquals('1', masked.charAt(0));
        assertEquals('X', masked.charAt(masked.length() - 1));
    }

    @Test
    void nullInput_returnsNull() {
        assertNull(MaskUtil.maskPhone(null));
        assertNull(MaskUtil.maskIdCard(null));
        assertNull(MaskUtil.mask(null, 3, 4, '*'));
    }

    @Test
    void emptyString_returnsEmpty() {
        assertEquals("", MaskUtil.maskPhone(""));
        assertEquals("", MaskUtil.maskIdCard(""));
    }

    @Test
    void phoneShorterThanKeepWindow_fullyMasked() {
        // 长度 7 <= 3+4，整串掩码，长度不变
        assertEquals("*******", MaskUtil.maskPhone("1234567"));
    }

    @Test
    void idCardWithTwoChars_fullyMasked() {
        // 长度 2 <= 1+1，整串掩码
        assertEquals("**", MaskUtil.maskIdCard("12"));
    }

    @Test
    void idCardWithThreeChars_keepsFirstAndLast() {
        // 长度 3 > 1+1，保留首尾
        assertEquals("1*3", MaskUtil.maskIdCard("123"));
    }

    @Test
    void genericMask_customWindowAndChar() {
        assertEquals("ab####gh", MaskUtil.mask("abcdefgh", 2, 2, '#'));
    }

    @Test
    void negativeKeep_throws() {
        assertThrows(IllegalArgumentException.class, () -> MaskUtil.mask("abc", -1, 1, '*'));
        assertThrows(IllegalArgumentException.class, () -> MaskUtil.mask("abc", 1, -1, '*'));
    }

    @Test
    void maskedMiddle_allMaskChars() {
        String masked = MaskUtil.maskPhone("13812345678");
        for (int i = MaskUtil.PHONE_KEEP_PREFIX; i < masked.length() - MaskUtil.PHONE_KEEP_SUFFIX; i++) {
            assertEquals(MaskUtil.MASK_CHAR, masked.charAt(i));
        }
    }
}
