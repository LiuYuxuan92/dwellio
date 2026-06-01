package com.rental.platform.common.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;

import com.rental.platform.common.entity.AuditLog;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.Example;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * {@link AuditService} 审计记录「完整且不可篡改（append-only）」的属性测试。
 *
 * <p>对应设计文档正确性属性 <b>Property 18：审计记录完整且不可篡改（append-only）</b>，
 * 校验需求 <b>9.8</b>（账户状态变更审计）、<b>13.5</b>（权限变更审计）、<b>21.7</b>
 * （订单状态流转审计）。属性在全量输入空间上断言四点不变量：</p>
 * <ol>
 *   <li><b>四要素完整且取值正确</b>：对任意合法输入，{@link AuditService#build} 返回的记录
 *       完整包含操作人、变更前状态、变更后状态、操作时间（另含 action/target 分类定位元数据），
 *       且操作人/前态/后态精确保留、action/target 原样保留；</li>
 *   <li><b>操作时间精确到秒</b>：opTime 的纳秒部分恒为 0，且等于输入时间截断到秒的结果——
 *       基于 {@link LocalDateTime} 与基于 {@link Clock}（生产 {@code append} 实际走的时间源）两条路径均成立；</li>
 *   <li><b>缺失要素必被拒</b>：任一必填要素缺失（operatorId 为 null、action/target 为 null 或空白、
 *       beforeState/afterState 为 null）时 {@code build} 抛出 {@link IllegalArgumentException}——
 *       即<b>不完整的审计记录永远无法被构造</b>；</li>
 *   <li><b>API 层 append-only（不可修改/删除）</b>：以反射断言 {@link AuditService} 的全部公开方法中，
 *       不存在任何修改/删除语义的方法（update/delete/modify/remove/edit/drop/...），写入入口唯一为
 *       {@code append}。这是「记录写入后不可被修改或删除」在运行时可验证的部分；
 *       数据库层的「禁止物理删除」由部署阶段（触发器 / 回收审计表 UPDATE/DELETE 授权）强制，见
 *       {@link AuditService} 类注释。</li>
 * </ol>
 *
 * <p>本类聚焦<b>全量输入空间的不变量</b>；具体正向/边界场景（固定时钟截断、单字段缺失、Mapper 落库委托等）
 * 由 {@link AuditServiceTest} 的示例/边界单元测试覆盖，二者互补而非重复。</p>
 */
class AuditCompletenessImmutabilityPropertyTest {

    /** 平台审计组件唯一的写入入口方法名。 */
    private static final String APPEND_ENTRY_POINT = "append";

    /**
     * 修改/删除语义的方法名前缀集合：append-only 组件不得暴露其中任意一种。
     * 覆盖常见的写改/物理删除动词，确保「写入后不可被修改或删除」在 API 表面成立。
     */
    private static final List<String> MUTATION_VERBS = List.of(
            "update", "delete", "modify", "remove", "edit", "drop",
            "truncate", "purge", "alter", "replace", "overwrite", "set");

    // ------------------------------------------------------------------
    // 生成器（智能约束到「合法输入空间」）
    // ------------------------------------------------------------------

    /** 操作人标识：覆盖全 long 域（含 Long.MIN/MAX、0、正负边界由 jqwik 自动纳入）。 */
    @Provide
    Arbitrary<Long> operatorIds() {
        return Arbitraries.longs();
    }

    /**
     * 非空白文本（action / target 用）：覆盖 ASCII 可打印、拉丁扩展、CJK 汉字等 Unicode 区段，
     * 并掺入推荐的 {@link AuditAction} 常量与典型 target 取值；过滤掉空白串以满足必填非空约束。
     */
    @Provide
    Arbitrary<String> nonBlankText() {
        Arbitrary<String> mixed = Arbitraries.strings()
                .withCharRange('\u0020', '\u007E')   // ASCII 可打印（含特殊字符）
                .withCharRange('\u00A1', '\u024F')   // 拉丁扩展
                .withCharRange('\u4E00', '\u9FA5')   // CJK 汉字
                .ofMinLength(1)
                .ofMaxLength(40)
                .filter(s -> !s.isBlank());
        Arbitrary<String> wellKnown = Arbitraries.of(
                AuditAction.ACCOUNT_STATUS_CHANGE,
                AuditAction.PERMISSION_CHANGE,
                AuditAction.ORDER_TRANSITION,
                "tenant:42", "role:3", "order:1001", "用户:99");
        return Arbitraries.oneOf(mixed, wellKnown);
    }

    /**
     * 任意状态文本（beforeState / afterState 用）：仅 null 被拒，空串/空白合法，故生成器允许空串、
     * 空白、Unicode、JSON 片段、注入特征串等，验证「非 null 即原样保留」。
     */
    @Provide
    Arbitrary<String> anyState() {
        Arbitrary<String> mixed = Arbitraries.strings()
                .withCharRange('\u0020', '\u007E')
                .withCharRange('\u00A1', '\u024F')
                .withCharRange('\u4E00', '\u9FA5')
                .ofMaxLength(60);
        Arbitrary<String> fixed = Arbitraries.of(
                "", " ", "   ", "正常", "已禁用", "待结算", "已结算",
                "{p:[1]}", "{p:[1,2]}", "<script>alert(1)</script>", "状态A→状态B");
        return Arbitraries.oneOf(mixed, fixed);
    }

    /**
     * 带亚秒纳秒的随机 {@link LocalDateTime}：逐字段组合（年 1970–2100、月 1–12、日 1–28 以规避月末差异、
     * 时 0–23、分 0–59、秒 0–59、纳秒 0–999,999,999）。纳秒域的非零取值用于充分触发「截断到秒」逻辑，
     * 边界值 0 由 jqwik 自动纳入。
     */
    @Provide
    Arbitrary<LocalDateTime> dateTimesWithNanos() {
        Arbitrary<Integer> years = Arbitraries.integers().between(1970, 2100);
        Arbitrary<Integer> months = Arbitraries.integers().between(1, 12);
        Arbitrary<Integer> days = Arbitraries.integers().between(1, 28);
        Arbitrary<Integer> hours = Arbitraries.integers().between(0, 23);
        Arbitrary<Integer> minutes = Arbitraries.integers().between(0, 59);
        Arbitrary<Integer> seconds = Arbitraries.integers().between(0, 59);
        Arbitrary<Integer> nanos = Arbitraries.integers().between(0, 999_999_999);
        return Combinators.combine(years, months, days, hours, minutes, seconds, nanos)
                .as((y, mo, d, h, mi, s, n) -> LocalDateTime.of(y, mo, d, h, mi, s, n));
    }

    /** 带亚秒纳秒的随机 {@link Instant}（1970–2100），用于构造固定 {@link Clock} 验证生产时间源路径。 */
    @Provide
    Arbitrary<Instant> instantsWithNanos() {
        Arbitrary<Long> epochSeconds = Arbitraries.longs().between(0L, 4_102_444_800L); // 1970-01-01 .. 2100-01-01
        Arbitrary<Integer> nanos = Arbitraries.integers().between(0, 999_999_999);
        return Combinators.combine(epochSeconds, nanos)
                .as(Instant::ofEpochSecond);
    }

    /** 缺失要素的注入维度：覆盖每一个必填要素的「缺失」形态（null / 空白）。 */
    enum MissingElement {
        OPERATOR_NULL, ACTION_NULL, ACTION_BLANK, TARGET_NULL, TARGET_BLANK, BEFORE_NULL, AFTER_NULL
    }

    // ------------------------------------------------------------------
    // 属性 1 + 2：四要素完整且取值正确，且操作时间精确到秒（LocalDateTime 路径）
    // ------------------------------------------------------------------

    // Feature: house-rental-platform, Property 18: 审计记录完整且不可篡改（append-only）——对任意 账户状态变更、权限变更或订单状态流转事件，系统生成的审计记录包含操作人标识、操作时间（精确到秒）、变更前状态与变更后状态四要素且取值正确，记录一经写入即不可被修改或删除。
    @Property(tries = 200)
    void build_validInputs_recordIsCompleteWithCorrectValuesAndSecondPrecision(
            @ForAll("operatorIds") Long operatorId,
            @ForAll("nonBlankText") String action,
            @ForAll("nonBlankText") String target,
            @ForAll("anyState") String beforeState,
            @ForAll("anyState") String afterState,
            @ForAll("dateTimesWithNanos") LocalDateTime opTime) {

        AuditLog log = AuditService.build(operatorId, action, target, beforeState, afterState, opTime);

        // (1) 四要素 + 分类元数据完整且取值正确（操作人/前态/后态精确保留，action/target 原样保留）。
        assertThat(log.getOperatorId()).as("操作人精确保留").isEqualTo(operatorId);
        assertThat(log.getAction()).as("操作类型原样保留").isEqualTo(action);
        assertThat(log.getTarget()).as("操作对象原样保留").isEqualTo(target);
        assertThat(log.getBeforeState()).as("变更前状态精确保留").isEqualTo(beforeState);
        assertThat(log.getAfterState()).as("变更后状态精确保留").isEqualTo(afterState);
        assertThat(log.getOpTime()).as("操作时间存在").isNotNull();

        // (2) 操作时间精确到秒：纳秒为 0，且等于输入截断到秒。
        assertThat(log.getOpTime().getNano()).as("操作时间纳秒部分必须为 0").isZero();
        assertThat(log.getOpTime())
                .as("操作时间应等于输入截断到秒")
                .isEqualTo(opTime.truncatedTo(ChronoUnit.SECONDS));
    }

    // ------------------------------------------------------------------
    // 属性 2'（Clock 路径）：生产 append 走的时间源同样产出「精确到秒」且四要素保留
    // ------------------------------------------------------------------

    // Feature: house-rental-platform, Property 18: 审计记录完整且不可篡改（append-only）——对任意 账户状态变更、权限变更或订单状态流转事件，系统生成的审计记录包含操作人标识、操作时间（精确到秒）、变更前状态与变更后状态四要素且取值正确，记录一经写入即不可被修改或删除。
    @Property(tries = 200)
    void build_withClock_truncatesToSecondAndPreservesElements(
            @ForAll("operatorIds") Long operatorId,
            @ForAll("nonBlankText") String action,
            @ForAll("nonBlankText") String target,
            @ForAll("anyState") String beforeState,
            @ForAll("anyState") String afterState,
            @ForAll("instantsWithNanos") Instant instant) {

        Clock fixedClock = Clock.fixed(instant, ZoneOffset.UTC);
        AuditLog log = AuditService.build(operatorId, action, target, beforeState, afterState, fixedClock);

        // 独立 oracle：当前时钟对应的本地时间截断到秒。
        LocalDateTime expected = LocalDateTime.ofInstant(instant, ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS);

        assertThat(log.getOpTime().getNano()).as("基于 Clock 构造时纳秒部分必须为 0").isZero();
        assertThat(log.getOpTime()).as("基于 Clock 的操作时间应等于截断到秒的当前时间").isEqualTo(expected);

        // 四要素仍精确保留。
        assertThat(log.getOperatorId()).isEqualTo(operatorId);
        assertThat(log.getAction()).isEqualTo(action);
        assertThat(log.getTarget()).isEqualTo(target);
        assertThat(log.getBeforeState()).isEqualTo(beforeState);
        assertThat(log.getAfterState()).isEqualTo(afterState);
    }

    // ------------------------------------------------------------------
    // 属性 3：任一必填要素缺失 => 构造被拒（不完整审计记录无法被构造）
    // ------------------------------------------------------------------

    // Feature: house-rental-platform, Property 18: 审计记录完整且不可篡改（append-only）——对任意 账户状态变更、权限变更或订单状态流转事件，系统生成的审计记录包含操作人标识、操作时间（精确到秒）、变更前状态与变更后状态四要素且取值正确，记录一经写入即不可被修改或删除。
    @Property(tries = 200)
    void build_withAnyMissingRequiredElement_isRejected(
            @ForAll MissingElement missing,
            @ForAll("operatorIds") Long operatorId,
            @ForAll("nonBlankText") String action,
            @ForAll("nonBlankText") String target,
            @ForAll("anyState") String beforeState,
            @ForAll("anyState") String afterState,
            @ForAll("dateTimesWithNanos") LocalDateTime opTime) {

        // 以一组「本应合法」的输入为基底，仅注入单一要素的缺失，确保被拒的唯一原因即该缺失要素。
        Long opId = operatorId;
        String act = action;
        String tgt = target;
        String before = beforeState;
        String after = afterState;
        switch (missing) {
            case OPERATOR_NULL -> opId = null;
            case ACTION_NULL -> act = null;
            case ACTION_BLANK -> act = "   ";
            case TARGET_NULL -> tgt = null;
            case TARGET_BLANK -> tgt = "   ";
            case BEFORE_NULL -> before = null;
            case AFTER_NULL -> after = null;
        }

        final Long fOpId = opId;
        final String fAct = act;
        final String fTgt = tgt;
        final String fBefore = before;
        final String fAfter = after;

        assertThatThrownBy(() -> AuditService.build(fOpId, fAct, fTgt, fBefore, fAfter, opTime))
                .as("缺失要素 %s 时必须拒绝构造审计记录", missing)
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ------------------------------------------------------------------
    // 属性 4：API 层 append-only —— 不存在任何修改/删除方法（运行时可验证部分）
    // ------------------------------------------------------------------

    /**
     * append-only 契约：{@link AuditService} 的全部<b>公开</b>方法中不得出现修改/删除语义的方法，
     * 唯一写入入口为 {@code append}。
     *
     * <p>这是「记录写入后不可被修改或删除」在 API 表面的强约束：扫描整个公开方法表（含潜在继承而来的
     * 公开方法），断言无任一方法名命中 {@link #MUTATION_VERBS} 中的写改/删除动词；同时确认写入入口
     * {@code append} 确实存在。DB 层的「无物理删除」由部署阶段加固（见类注释），不在运行时断言范围内。</p>
     *
     * <p>本断言无需随机输入，故以 {@code @Example}（零参数属性）形式给出；与 {@link AuditServiceTest}
     * 中基于<b>声明方法</b>且面向不同动词集合的 append-only 检查互补。</p>
     */
    // Feature: house-rental-platform, Property 18: 审计记录完整且不可篡改（append-only）——对任意 账户状态变更、权限变更或订单状态流转事件，系统生成的审计记录包含操作人标识、操作时间（精确到秒）、变更前状态与变更后状态四要素且取值正确，记录一经写入即不可被修改或删除。
    @Example
    void auditService_publicApi_isAppendOnly_noMutationOrDeletionMethods() {
        List<String> publicMethodNames = Arrays.stream(AuditService.class.getMethods())
                .filter(m -> Modifier.isPublic(m.getModifiers()))
                .filter(m -> !m.isSynthetic())
                .map(Method::getName)
                .toList();

        for (String name : publicMethodNames) {
            String lower = name.toLowerCase();
            boolean isMutation = MUTATION_VERBS.stream().anyMatch(lower::startsWith);
            assertThat(isMutation)
                    .as("append-only 组件不应暴露修改/删除方法，但发现: %s", name)
                    .isFalse();
        }

        // 写入入口唯一存在：append。
        assertThat(publicMethodNames).as("唯一写入入口 append 必须存在").contains(APPEND_ENTRY_POINT);
    }
}
