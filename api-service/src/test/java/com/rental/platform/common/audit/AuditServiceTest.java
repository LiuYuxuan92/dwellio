package com.rental.platform.common.audit;

import com.rental.platform.common.entity.AuditLog;
import com.rental.platform.common.mapper.AuditLogMapper;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AuditService} 示例与边界单元测试。
 *
 * <p>验证只追加审计组件的具体场景：四要素写入、操作时间精确到秒、必填要素缺失被拒、
 * append 经 Mapper 落库、查询委托、append-only 契约（无任何 update/delete 方法）。
 * 全量输入空间的不变量由属性测试任务 3.9（Property 18）覆盖。</p>
 */
class AuditServiceTest {

    /** 固定到某秒的时钟（带亚秒偏移），用于验证截断行为。 */
    private static Clock fixedClockWithSubSecond() {
        // 2024-05-20T10:30:45.123456789Z
        Instant base = Instant.parse("2024-05-20T10:30:45Z").plusNanos(123_456_789);
        return Clock.fixed(base, ZoneOffset.UTC);
    }

    @Test
    void build_withClock_setsAllFourElements() {
        AuditLog log = AuditService.build(
                100L, AuditAction.ACCOUNT_STATUS_CHANGE, "tenant:42",
                "正常", "已禁用", fixedClockWithSubSecond());

        assertEquals(100L, log.getOperatorId());
        assertEquals(AuditAction.ACCOUNT_STATUS_CHANGE, log.getAction());
        assertEquals("tenant:42", log.getTarget());
        assertEquals("正常", log.getBeforeState());
        assertEquals("已禁用", log.getAfterState());
        assertNotNull(log.getOpTime());
    }

    @Test
    void build_truncatesOpTimeToSecond() {
        AuditLog log = AuditService.build(
                1L, "X", "t", "a", "b",
                LocalDateTime.of(2024, 1, 2, 3, 4, 5, 999_000_000));

        assertEquals(0, log.getOpTime().getNano(), "操作时间必须精确到秒（纳秒部分为 0）");
        assertEquals(LocalDateTime.of(2024, 1, 2, 3, 4, 5), log.getOpTime());
    }

    @Test
    void build_clockBased_truncatesSubSecond() {
        AuditLog log = AuditService.build(1L, "X", "t", "a", "b", fixedClockWithSubSecond());
        assertEquals(0, log.getOpTime().getNano(), "基于时钟构造时同样应截断到秒");
    }

    @Test
    void build_nullOperatorId_throws() {
        assertThrows(IllegalArgumentException.class,
                () -> AuditService.build(null, "X", "t", "a", "b",
                        LocalDateTime.now()));
    }

    @Test
    void build_blankAction_throws() {
        assertThrows(IllegalArgumentException.class,
                () -> AuditService.build(1L, "  ", "t", "a", "b", LocalDateTime.now()));
    }

    @Test
    void build_blankTarget_throws() {
        assertThrows(IllegalArgumentException.class,
                () -> AuditService.build(1L, "X", "", "a", "b", LocalDateTime.now()));
    }

    @Test
    void build_nullBeforeOrAfterState_throws() {
        assertThrows(IllegalArgumentException.class,
                () -> AuditService.build(1L, "X", "t", null, "b", LocalDateTime.now()));
        assertThrows(IllegalArgumentException.class,
                () -> AuditService.build(1L, "X", "t", "a", null, LocalDateTime.now()));
    }

    @Test
    void append_buildsRecordAndInsertsViaMapper() {
        AuditLogMapper mapper = mock(AuditLogMapper.class);
        when(mapper.insert(any(AuditLog.class))).thenReturn(1);
        AuditService service = new AuditService(mapper, fixedClockWithSubSecond());

        AuditLog log = service.append(7L, AuditAction.PERMISSION_CHANGE, "role:3",
                "{p:[1]}", "{p:[1,2]}");

        // 四要素正确
        assertEquals(7L, log.getOperatorId());
        assertEquals(AuditAction.PERMISSION_CHANGE, log.getAction());
        assertEquals("role:3", log.getTarget());
        assertEquals("{p:[1]}", log.getBeforeState());
        assertEquals("{p:[1,2]}", log.getAfterState());
        // 精确到秒
        assertEquals(0, log.getOpTime().getNano());
        // 确实通过 mapper.insert 落库
        verify(mapper).insert(log);
    }

    @Test
    void append_missingElement_doesNotInsert() {
        AuditLogMapper mapper = mock(AuditLogMapper.class);
        AuditService service = new AuditService(mapper, fixedClockWithSubSecond());

        assertThrows(IllegalArgumentException.class,
                () -> service.append(null, "X", "t", "a", "b"));
        // 校验失败时不得落库
        verify(mapper, org.mockito.Mockito.never()).insert(any(AuditLog.class));
    }

    @Test
    void findByTarget_delegatesToMapperAndReturnsRecords() {
        AuditLogMapper mapper = mock(AuditLogMapper.class);
        List<AuditLog> expected = List.of(new AuditLog());
        when(mapper.selectList(any())).thenReturn(expected);
        AuditService service = new AuditService(mapper, Clock.systemUTC());

        assertSame(expected, service.findByTarget("tenant:1"));
    }

    @Test
    void findByOperator_delegatesToMapper() {
        AuditLogMapper mapper = mock(AuditLogMapper.class);
        List<AuditLog> expected = List.of(new AuditLog());
        when(mapper.selectList(any())).thenReturn(expected);
        AuditService service = new AuditService(mapper, Clock.systemUTC());

        assertSame(expected, service.findByOperator(9L));
    }

    @Test
    void findByTimeRange_invalidRange_throws() {
        AuditLogMapper mapper = mock(AuditLogMapper.class);
        AuditService service = new AuditService(mapper, Clock.systemUTC());

        LocalDateTime start = LocalDateTime.of(2024, 6, 1, 0, 0);
        LocalDateTime end = LocalDateTime.of(2024, 5, 1, 0, 0);
        assertThrows(IllegalArgumentException.class,
                () -> service.findByTimeRange(start, end));
        verify(mapper, org.mockito.Mockito.never()).selectList(any());
    }

    @Test
    void findByTimeRange_validRange_delegatesToMapper() {
        AuditLogMapper mapper = mock(AuditLogMapper.class);
        when(mapper.selectList(any())).thenReturn(List.of());
        AuditService service = new AuditService(mapper, Clock.systemUTC());

        List<AuditLog> result = service.findByTimeRange(
                LocalDateTime.of(2024, 5, 1, 0, 0),
                LocalDateTime.of(2024, 6, 1, 0, 0));
        assertTrue(result.isEmpty());
        verify(mapper).selectList(any());
    }

    /**
     * append-only 契约：{@link AuditService} 不得暴露任何修改/删除审计记录的方法。
     *
     * <p>以反射扫描所有 public 方法名，断言不存在 update/delete/modify/remove 等语义的写改方法。
     * 这是"记录写入后不可修改或删除"在 API 层的强制约束（运行时无法证明 DB 物理不可删，
     * 由部署阶段触发器/权限加固）。</p>
     */
    @Test
    void api_isAppendOnly_noMutationOrDeletionMethods() {
        for (Method m : AuditService.class.getDeclaredMethods()) {
            if (m.isSynthetic()) {
                continue;
            }
            String name = m.getName().toLowerCase();
            assertFalse(name.startsWith("update") || name.startsWith("delete")
                            || name.startsWith("modify") || name.startsWith("remove")
                            || name.startsWith("set") || name.startsWith("edit"),
                    "append-only 组件不应暴露修改/删除方法，但发现: " + m.getName());
        }
    }
}
