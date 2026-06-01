package com.rental.platform.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.atomic.AtomicBoolean;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.Example;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

import com.rental.platform.common.exception.ValidationException;

/**
 * {@link InputGuard} 输入校验防注入的属性测试。
 *
 * <p>对应设计文档正确性属性 <b>Property 41：输入校验防注入</b>，校验需求 <b>26.7 / 26.8</b>：
 * 对任意外部输入（含<b>超长字符串</b>、<b>SQL/XSS 注入特征字符串</b>），ApiService 对未通过格式或长度
 * 校验的输入予以<b>拒绝、不执行后续业务处理</b>。</p>
 *
 * <h2>测试构成（三条拒绝属性 + 一条互补接受属性）</h2>
 * <ol>
 *   <li><b>超长串被拒</b>：长度超过所选 maxLength 的输入，{@code isWithinLength == false} 且
 *       {@link InputGuard#requireValid} 抛 {@link ValidationException}；</li>
 *   <li><b>SQL 注入特征串被拒</b>：嵌入已知 SQL 注入特征（{@code ' OR 1=1}、{@code ; DROP TABLE}、
 *       {@code UNION SELECT}、注释符 {@code --} / {@code /* *}{@code /} 等）的输入，
 *       {@code containsSqlInjection == true}、{@code containsInjection == true} 且 requireValid 抛异常；</li>
 *   <li><b>XSS 注入特征串被拒</b>：嵌入 {@code <script>}、{@code javascript:}、{@code onerror=} 等特征的输入，
 *       {@code containsCrossSiteScripting == true}、{@code containsInjection == true} 且 requireValid 抛异常；</li>
 *   <li><b>合法受限输入被接受（防过度拦截）</b>：纯中文/数字/空格且在长度内、严格不含任何注入子串的输入，
 *       {@code isSafe == true} 且 requireValid 放行——守护“不误伤合法输入”。</li>
 * </ol>
 *
 * <h2>“不执行后续业务”建模（需求 26.8）</h2>
 * <p>用一个 {@link AtomicBoolean} 业务标志位包裹在 requireValid 之后：当 requireValid 抛出异常时，
 * 其后的 {@code businessExecuted.set(true)} 永远不会被执行，断言标志位保持 {@code false}，
 * 即“校验失败立即拒绝、不进入业务层”。</p>
 *
 * <h2>生成器为何不会产生“假阳性的良性串”</h2>
 * <p>拒绝类生成器仅生成<b>确实含攻击语义或确实超长</b>的输入：超长串使用<b>纯数字</b>字母表
 * （不含空白、引号、尖括号等特殊符号，故绝不命中任何注入特征，拒绝纯由长度触发）；注入串以
 * 固定的攻击载荷为核心、外围仅拼接<b>纯中文/数字/空格</b>的良性串（不改变载荷自身的命中）。
 * 接受类良性生成器严格限制在中文/数字/空格字母表，杜绝形成任何 SQL/XSS 关键字或特殊符号——
 * 与实现的检测语义保持一致（例如 {@code "a < b"} 中 {@code <} 后为空格，按文档不视为标签）。</p>
 */
class InputGuardInjectionPropertyTest {

    /**
     * SQL 注入特征载荷：每一条都至少命中 {@code InputGuard} 的一个 SQL 注入模式。
     * 覆盖布尔恒真、联合查询、堆叠 DDL/DML、注释符、存储过程、时间盲注等典型形态。
     */
    private static final String[] SQL_PAYLOADS = {
            "' OR 1=1",
            "' OR '1'='1",
            "admin' or 'a'='a",
            "admin'--",
            "value -- comment",
            "1; DROP TABLE users",
            "; DELETE FROM accounts",
            "DROP TABLE listing",
            "1 UNION SELECT username, password FROM admin_user",
            "1 UNION ALL SELECT NULL, NULL",
            "SELECT * FROM admin_user",
            "name'); INSERT INTO role VALUES (1)",
            "'; EXEC xp_cmdshell('dir')",
            "/* block comment */",
            "1 OR SLEEP(5)",
            "'; WAITFOR DELAY '0:0:5'",
    };

    /**
     * XSS（跨站脚本）特征载荷：每一条都至少命中 {@code InputGuard} 的一个 XSS 模式。
     * 覆盖 script 标签、伪协议、事件处理器属性、危险标签、CSS expression 等。
     */
    private static final String[] XSS_PAYLOADS = {
            "<script>alert('xss')</script>",
            "<SCRIPT SRC=//evil.example/x.js></SCRIPT>",
            "javascript:alert(document.cookie)",
            "vbscript:msgbox(1)",
            "<img src=x onerror=alert(1)>",
            "<svg onload=alert(1)>",
            "<iframe src=https://evil.example></iframe>",
            "<body onload=alert(1)>",
            "<a href=# onclick=evil()>click</a>",
            "<div style=\"width:expression(alert(1))\">x</div>",
            "<input onfocus=alert(1) autofocus>",
    };

    // ---------------------------------------------------------------------
    // 生成器
    // ---------------------------------------------------------------------

    /** 良性外围串（纯中文/数字/空格，长度 0–40），拼接在注入载荷前后，不影响载荷自身命中。 */
    private Arbitrary<String> benignAffix() {
        return Arbitraries.strings()
                .withCharRange('\u4e00', '\u9fa5')
                .withCharRange('0', '9')
                .withChars(' ')
                .ofMinLength(0)
                .ofMaxLength(40);
    }

    /**
     * 超长串用例：maxLength ∈ [1,50]，配以长度严格大于 maxLength 的<b>纯数字</b>串
     * （纯数字保证：不为空白、不含任何注入特征，故拒绝完全由长度触发）。
     */
    @Provide
    Arbitrary<OverLongInput> overLongInputs() {
        return Arbitraries.integers().between(1, 50).flatMap(max ->
                Arbitraries.strings()
                        .withCharRange('0', '9')
                        .ofMinLength(max + 1)
                        .ofMaxLength(max + 150)
                        .map(value -> new OverLongInput(max, value)));
    }

    /** SQL 注入输入：良性前缀 + SQL 载荷 + 良性后缀。 */
    @Provide
    Arbitrary<String> sqlInjectionInputs() {
        return Combinators.combine(benignAffix(), Arbitraries.of(SQL_PAYLOADS), benignAffix())
                .as((prefix, payload, suffix) -> prefix + payload + suffix);
    }

    /** XSS 注入输入：良性前缀 + XSS 载荷 + 良性后缀。 */
    @Provide
    Arbitrary<String> xssInjectionInputs() {
        return Combinators.combine(benignAffix(), Arbitraries.of(XSS_PAYLOADS), benignAffix())
                .as((prefix, payload, suffix) -> prefix + payload + suffix);
    }

    /** 合法受限输入：纯中文/数字/空格，长度 1–200，严格不含任何注入子串。 */
    @Provide
    Arbitrary<String> benignInputs() {
        Arbitrary<String> randomCjk = Arbitraries.strings()
                .withCharRange('\u4e00', '\u9fa5')
                .withCharRange('0', '9')
                .withChars(' ')
                .ofMinLength(1)
                .ofMaxLength(200);
        // 固定良性样例（含字母/邮箱/单破折号/数学不等式等已核验安全的代表性文本）。
        Arbitrary<String> fixed = Arbitraries.of(
                "张三",
                "北京市朝阳区某小区 3室1厅 5000元",
                "13800138000",
                "Zhang San",
                "user_123",
                "价格区间 3000 至 5000",
                "押一付三，看房请提前预约",
                "name.surname@example.com",
                "a < b 且 b > c 的数学描述"); // < 后为空格，按文档不视为 HTML 标签
        return Arbitraries.oneOf(randomCjk, fixed);
    }

    // ---------------------------------------------------------------------
    // 属性 1：超长串被拒绝且不执行业务
    // ---------------------------------------------------------------------

    // Feature: house-rental-platform, Property 41: 输入校验防注入——对任意 外部输入（包含超长字符串、SQL/XSS 注入特征字符串），ApiService 对未通过格式或长度校验的输入予以拒绝、不执行后续业务处理，且数据库查询始终采用参数化方式（注入特征不改变查询语义）。
    @Property(tries = 200)
    void overLongInput_isRejected_andBusinessNotExecuted(@ForAll("overLongInputs") OverLongInput input) {
        // (1) 长度判定：超过上限 -> false
        assertThat(InputGuard.isWithinLength(input.value(), input.maxLength()))
                .as("长度超过上限应判定为不合法")
                .isFalse();
        // 纯数字串不含任何注入特征：拒绝完全由长度触发
        assertThat(InputGuard.containsInjection(input.value()))
                .as("纯数字超长串不应含注入特征")
                .isFalse();
        assertThat(InputGuard.isSafe(input.value(), input.maxLength()))
                .as("超长输入综合判定应为不安全")
                .isFalse();

        // (2) requireValid 抛 ValidationException，且其后的业务永不执行（需求 26.8）
        AtomicBoolean businessExecuted = new AtomicBoolean(false);
        assertThatThrownBy(() -> {
            InputGuard.requireValid("字段", input.value(), input.maxLength());
            businessExecuted.set(true); // 不应到达
        }).isInstanceOf(ValidationException.class);
        assertThat(businessExecuted)
                .as("校验失败后不得执行后续业务")
                .isFalse();
    }

    // ---------------------------------------------------------------------
    // 属性 2：SQL 注入特征串被拒绝且不执行业务
    // ---------------------------------------------------------------------

    // Feature: house-rental-platform, Property 41: 输入校验防注入——对任意 外部输入（包含超长字符串、SQL/XSS 注入特征字符串），ApiService 对未通过格式或长度校验的输入予以拒绝、不执行后续业务处理，且数据库查询始终采用参数化方式（注入特征不改变查询语义）。
    @Property(tries = 200)
    void sqlInjectionInput_isRejected_andBusinessNotExecuted(@ForAll("sqlInjectionInputs") String input) {
        assertThat(InputGuard.containsSqlInjection(input))
                .as("应识别 SQL 注入特征: <%s>", input)
                .isTrue();
        assertThat(InputGuard.containsInjection(input))
                .as("应识别为注入: <%s>", input)
                .isTrue();
        assertThat(InputGuard.isSafe(input, InputGuard.DEFAULT_MAX_LENGTH))
                .as("含 SQL 注入特征应判定为不安全: <%s>", input)
                .isFalse();

        AtomicBoolean businessExecuted = new AtomicBoolean(false);
        assertThatThrownBy(() -> {
            InputGuard.requireValid("关键字", input, InputGuard.DEFAULT_MAX_LENGTH);
            businessExecuted.set(true); // 不应到达
        }).isInstanceOf(ValidationException.class);
        assertThat(businessExecuted)
                .as("拒绝注入后不得执行后续业务")
                .isFalse();
    }

    // ---------------------------------------------------------------------
    // 属性 3：XSS 注入特征串被拒绝且不执行业务
    // ---------------------------------------------------------------------

    // Feature: house-rental-platform, Property 41: 输入校验防注入——对任意 外部输入（包含超长字符串、SQL/XSS 注入特征字符串），ApiService 对未通过格式或长度校验的输入予以拒绝、不执行后续业务处理，且数据库查询始终采用参数化方式（注入特征不改变查询语义）。
    @Property(tries = 200)
    void xssInjectionInput_isRejected_andBusinessNotExecuted(@ForAll("xssInjectionInputs") String input) {
        assertThat(InputGuard.containsCrossSiteScripting(input))
                .as("应识别 XSS 特征: <%s>", input)
                .isTrue();
        assertThat(InputGuard.containsInjection(input))
                .as("应识别为注入: <%s>", input)
                .isTrue();
        assertThat(InputGuard.isSafe(input, InputGuard.DEFAULT_MAX_LENGTH))
                .as("含 XSS 特征应判定为不安全: <%s>", input)
                .isFalse();

        AtomicBoolean businessExecuted = new AtomicBoolean(false);
        assertThatThrownBy(() -> {
            InputGuard.requireValid("昵称", input, InputGuard.DEFAULT_MAX_LENGTH);
            businessExecuted.set(true); // 不应到达
        }).isInstanceOf(ValidationException.class);
        assertThat(businessExecuted)
                .as("拒绝注入后不得执行后续业务")
                .isFalse();
    }

    // ---------------------------------------------------------------------
    // 属性 4（互补）：合法受限输入被接受，业务正常执行（防过度拦截）
    // ---------------------------------------------------------------------

    // Feature: house-rental-platform, Property 41: 输入校验防注入——对任意 外部输入（包含超长字符串、SQL/XSS 注入特征字符串），ApiService 对未通过格式或长度校验的输入予以拒绝、不执行后续业务处理，且数据库查询始终采用参数化方式（注入特征不改变查询语义）。
    @Property(tries = 200)
    void benignBoundedInput_isAccepted_andBusinessExecuted(@ForAll("benignInputs") String input) {
        assertThat(InputGuard.containsInjection(input))
                .as("合法受限输入不应被判为注入: <%s>", input)
                .isFalse();
        assertThat(InputGuard.isSafe(input, InputGuard.DEFAULT_MAX_LENGTH))
                .as("合法且在长度内的输入应判定为安全: <%s>", input)
                .isTrue();

        AtomicBoolean businessExecuted = new AtomicBoolean(false);
        InputGuard.requireValid("字段", input, InputGuard.DEFAULT_MAX_LENGTH);
        businessExecuted.set(true); // 校验放行后应到达
        assertThat(businessExecuted)
                .as("合法输入应放行并执行后续业务")
                .isTrue();
    }

    // ---------------------------------------------------------------------
    // 锚定示例（固定取值演示“拒绝且不执行业务”机制）
    // ---------------------------------------------------------------------

    @Example
    void example_classicSqlTautology_blocksBusiness() {
        AtomicBoolean businessExecuted = new AtomicBoolean(false);
        assertThatThrownBy(() -> {
            InputGuard.requireValid("关键字", "' OR 1=1 --", 50);
            businessExecuted.set(true);
        }).isInstanceOf(ValidationException.class);
        assertThat(businessExecuted).isFalse();
    }

    @Example
    void example_scriptTagXss_blocksBusiness() {
        AtomicBoolean businessExecuted = new AtomicBoolean(false);
        assertThatThrownBy(() -> {
            InputGuard.requireValid("昵称", "<script>steal()</script>", 100);
            businessExecuted.set(true);
        }).isInstanceOf(ValidationException.class);
        assertThat(businessExecuted).isFalse();
    }

    /** 超长串/SQL/XSS 用例载体：maxLength 与待校验值。 */
    record OverLongInput(int maxLength, String value) {
    }
}
