package com.rental.platform.common.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.rental.platform.common.exception.ValidationException;

/**
 * {@link InputGuard} 示例与边界单元测试。
 *
 * <p>覆盖长度校验、SQL 注入特征、XSS 特征的代表性正反例与 {@link InputGuard#requireValid} 的拒绝行为；
 * 全量随机输入空间的不变量由属性测试任务 3.11（Property 41）覆盖。</p>
 */
class InputGuardTest {

    // ---------- 长度校验 ----------

    @Test
    void withinLength_nullAlwaysValid() {
        assertTrue(InputGuard.isWithinLength(null, 0));
        assertTrue(InputGuard.isWithinLength(null, 100));
    }

    @Test
    void withinLength_boundary() {
        assertTrue(InputGuard.isWithinLength("abc", 3));
        assertFalse(InputGuard.isWithinLength("abcd", 3));
    }

    @Test
    void withinLength_negativeMaxThrows() {
        assertThrows(IllegalArgumentException.class, () -> InputGuard.isWithinLength("a", -1));
    }

    // ---------- SQL 注入特征 ----------

    @Test
    void sqlInjection_booleanTautology() {
        assertTrue(InputGuard.containsSqlInjection("' OR 1=1"));
        assertTrue(InputGuard.containsSqlInjection("admin' or '1'='1"));
        assertTrue(InputGuard.containsSqlInjection("1' or 'a'='a"));
    }

    @Test
    void sqlInjection_unionSelect() {
        assertTrue(InputGuard.containsSqlInjection("1 UNION SELECT username, password FROM users"));
        assertTrue(InputGuard.containsSqlInjection("x union all select 1"));
    }

    @Test
    void sqlInjection_stackedAndDropAndComment() {
        assertTrue(InputGuard.containsSqlInjection("1; DROP TABLE users"));
        assertTrue(InputGuard.containsSqlInjection("DROP TABLE account"));
        assertTrue(InputGuard.containsSqlInjection("value -- comment"));
        assertTrue(InputGuard.containsSqlInjection("1 /* block */"));
    }

    @Test
    void sqlInjection_benignTextNotFlagged() {
        // 普通中文/英文文本不应被误判
        assertFalse(InputGuard.containsSqlInjection("北京市朝阳区某小区 3 室 1 厅"));
        assertFalse(InputGuard.containsSqlInjection("月租金 5000 元，押一付三"));
        assertFalse(InputGuard.containsSqlInjection("Zhang San"));
    }

    // ---------- XSS 特征 ----------

    @Test
    void xss_scriptTag() {
        assertTrue(InputGuard.containsCrossSiteScripting("<script>alert(1)</script>"));
        assertTrue(InputGuard.containsCrossSiteScripting("<SCRIPT SRC=//evil.js>"));
    }

    @Test
    void xss_javascriptProtocolAndEventHandler() {
        assertTrue(InputGuard.containsCrossSiteScripting("javascript:alert(document.cookie)"));
        assertTrue(InputGuard.containsCrossSiteScripting("<img src=x onerror=alert(1)>"));
        assertTrue(InputGuard.containsCrossSiteScripting("<svg onload=alert(1)>"));
    }

    @Test
    void xss_benignTextNotFlagged() {
        assertFalse(InputGuard.containsCrossSiteScripting("价格区间 3000-5000"));
        assertFalse(InputGuard.containsCrossSiteScripting("a < b 且 b > c 的数学描述")); // < 后为空格，非标签
    }

    // ---------- 综合 isSafe ----------

    @Test
    void isSafe_trueForCleanShortInput() {
        assertTrue(InputGuard.isSafe("正常的房源描述", 100));
    }

    @Test
    void isSafe_falseForTooLong() {
        String tooLong = "a".repeat(InputGuard.DEFAULT_MAX_LENGTH + 1);
        assertFalse(InputGuard.isSafe(tooLong));
    }

    @Test
    void isSafe_falseForInjection() {
        assertFalse(InputGuard.isSafe("' OR 1=1 --", 100));
        assertFalse(InputGuard.isSafe("<script>x</script>", 100));
    }

    // ---------- requireValid 拒绝行为 ----------

    @Test
    void requireValid_passesForCleanInput() {
        // 不抛异常即通过
        InputGuard.requireValid("昵称", "张三", 20);
        InputGuard.requireValid("可空字段", null, 20);
        InputGuard.requireValid("可空字段", "", 20);
    }

    @Test
    void requireValid_rejectsTooLong() {
        ValidationException ex = assertThrows(ValidationException.class,
                () -> InputGuard.requireValid("昵称", "abcdef", 3));
        assertTrue(ex.getMessage().contains("昵称"));
    }

    @Test
    void requireValid_rejectsInjection() {
        assertThrows(ValidationException.class,
                () -> InputGuard.requireValid("关键字", "'; DROP TABLE listing", 50));
    }

    @Test
    void requireValid_requiredRejectsBlank() {
        assertThrows(ValidationException.class,
                () -> InputGuard.requireValid("手机号", "  ", 11, true));
    }

    @Test
    void requireValid_validationErrorMapsTo400Code() {
        ValidationException ex = assertThrows(ValidationException.class,
                () -> InputGuard.requireValid("x", "<script>", 100));
        assertEquals(1000, ex.getCode()); // VALIDATION_FAILED -> 400/1xxx
    }

    @Test
    void utilityClass_cannotBeInstantiatedReflectively() {
        // 工具类构造抛 AssertionError（经反射包装为 InvocationTargetException 的 cause）
        assertThrows(Exception.class, () -> {
            var ctor = InputGuard.class.getDeclaredConstructor();
            ctor.setAccessible(true);
            ctor.newInstance();
        });
    }
}
