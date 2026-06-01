package com.rental.platform.common.security;

import java.util.regex.Pattern;

import com.rental.platform.common.exception.ValidationException;

/**
 * 外部输入校验与防注入卫士（输入层纵深防御）。
 *
 * <p>对全部外部输入执行<b>格式与长度校验</b>，并识别常见的 <b>SQL 注入</b>与 <b>跨站脚本（XSS）</b>
 * 攻击特征串，校验失败立即拒绝、不进入业务层（需求 26.7/26.8）。校验属性
 * <b>Property 41（输入校验防注入）</b>：对超长串、SQL/XSS 注入特征串，本卫士判定为不安全并拒绝。</p>
 *
 * <h2>防御纵深定位（重要）</h2>
 * <p>数据库注入的<b>主防御</b>是 DAO 层的<b>参数化查询</b>（MyBatis {@code #{}} 占位符，需求 26.7），
 * 注入特征字符串经参数化绑定后只会作为数据值、不改变 SQL 语义。本类是<b>入口层的纵深防御
 * （defense-in-depth）</b>：在请求进入业务逻辑前拦截明显的恶意特征串与超长/超界输入，降低攻击面，
 * 但<b>不</b>取代参数化查询，也不作为唯一防线。</p>
 *
 * <h2>设计为纯函数（可测试）</h2>
 * <p>本类全部为无状态静态方法，判定逻辑确定、可被属性测试（task 3.11 / Property 41）以海量随机输入驱动。
 * 检测基于预编译的大小写不敏感正则集合：命中任一特征即判定为不安全。</p>
 *
 * <h2>误报取舍</h2>
 * <p>作为安全卫士，本类在“可疑即拒绝”与“尽量不误伤合法输入”之间取较保守策略：仅对具有明确攻击语义的
 * 结构（如 {@code ' OR 1=1}、{@code UNION SELECT}、{@code ; DROP TABLE}、SQL 注释符、{@code <script>}、
 * {@code javascript:}、事件处理器 {@code onerror=} 等）告警，普通含特殊符号的文本一般不被误判。
 * 业务字段仍应叠加各自的格式约束（Bean Validation）。</p>
 *
 * <p>本类为不可实例化的工具类，所有方法线程安全。</p>
 */
public final class InputGuard {

    /** 通用文本字段的默认最大长度（字符）。具体业务字段应按其约束传入更严格的上限。 */
    public static final int DEFAULT_MAX_LENGTH = 2000;

    /**
     * SQL 注入特征模式集合（大小写不敏感）。命中任一即判定包含 SQL 注入特征。
     *
     * <p>覆盖：布尔恒真注入（{@code ' OR 1=1} / {@code or 1=1} / {@code 'a'='a}）、
     * 联合查询注入（{@code UNION SELECT}）、堆叠语句（{@code ; DROP/DELETE/...}）、
     * 典型 DML/DDL 片段、SQL 注释符（{@code --} / {@code /*} / {@code *}{@code /}）、
     * 危险存储过程（{@code xp_} / {@code sp_} / {@code exec}）。</p>
     */
    /**
     * ASCII 词前界（leading boundary）。等价于在 ASCII 单词字符上的 {@code \b}，但<b>仅</b>以
     * {@code [A-Za-z0-9_]} 判定“词字符”。
     *
     * <p><b>为何不用 {@code \b}：</b>Java 的 {@code \b} 通过 {@code Character.isLetterOrDigit(ch)}
     * 判定词字符，<b>CJK 等非 ASCII 字母也算词字符</b>。因此当非 ASCII 字母紧贴 ASCII 关键字时
     * （如 {@code 一DROP TABLE}、{@code 氵SELECT * FROM admin_user}），{@code 一}/{@code 氵} 与
     * {@code D}/{@code S} 之间<b>没有</b> {@code \b} 词边界，导致以 {@code \b} 锚定的关键字模式漏判
     * （under-blocking 检测缺口）。改用显式 ASCII 字符类的前/后向断言后，任意非 ASCII 邻接字符
     * （以及串首/串尾、空白、标点）都构成边界，攻击特征即可被识别；同时仍能避免命中更长的 ASCII
     * 标识符内部（如 {@code dropdown}、{@code selection} 不会被误判）。</p>
     */
    private static final String WB_BEFORE = "(?<![A-Za-z0-9_])";

    /** ASCII 词后界（trailing boundary）。语义同 {@link #WB_BEFORE}，作用于关键字尾部。 */
    private static final String WB_AFTER = "(?![A-Za-z0-9_])";

    private static final Pattern[] SQL_PATTERNS = {
            // 引号 + OR/AND + 比较，覆盖 ' OR 1=1 、' or 'a'='a
            Pattern.compile("('|%27)\\s*(or|and)" + WB_AFTER, Pattern.CASE_INSENSITIVE),
            // OR/AND 1=1 、 OR 'a'='a' 形式的恒真比较
            Pattern.compile(WB_BEFORE + "(or|and)" + WB_AFTER
                    + "\\s+['\"]?[\\w]+['\"]?\\s*=\\s*['\"]?[\\w]+['\"]?",
                    Pattern.CASE_INSENSITIVE),
            // UNION [ALL] SELECT
            Pattern.compile(WB_BEFORE + "union" + WB_AFTER + "(\\s+all)?\\s+" + WB_BEFORE + "select" + WB_AFTER,
                    Pattern.CASE_INSENSITIVE),
            // DROP/TRUNCATE/ALTER TABLE|DATABASE
            Pattern.compile(WB_BEFORE + "(drop|truncate|alter)\\s+(table|database)" + WB_AFTER,
                    Pattern.CASE_INSENSITIVE),
            // 堆叠语句：; 后接危险关键字
            Pattern.compile(";\\s*(drop|delete|insert|update|truncate|alter|create|exec|execute|merge)" + WB_AFTER,
                    Pattern.CASE_INSENSITIVE),
            // SELECT ... FROM
            Pattern.compile(WB_BEFORE + "select" + WB_AFTER + ".+" + WB_BEFORE + "from" + WB_AFTER,
                    Pattern.CASE_INSENSITIVE | Pattern.DOTALL),
            // INSERT INTO / DELETE FROM / UPDATE x SET
            Pattern.compile(WB_BEFORE + "(insert\\s+into|delete\\s+from|update\\s+\\w+\\s+set)" + WB_AFTER,
                    Pattern.CASE_INSENSITIVE),
            // 危险存储过程 / 命令执行
            Pattern.compile(WB_BEFORE + "(exec|execute)\\s+|" + WB_BEFORE + "(xp_|sp_)\\w+",
                    Pattern.CASE_INSENSITIVE),
            // SQL 注释符：行注释 -- 、块注释 /* */
            Pattern.compile("(--)|(/\\*)|(\\*/)"),
            // sleep/benchmark 时间盲注
            Pattern.compile(WB_BEFORE + "(sleep|benchmark|waitfor\\s+delay)" + WB_AFTER + "\\s*\\(?",
                    Pattern.CASE_INSENSITIVE),
    };

    /**
     * XSS（跨站脚本）特征模式集合（大小写不敏感）。命中任一即判定包含 XSS 特征。
     *
     * <p>覆盖：{@code <script>} 标签、{@code javascript:} / {@code vbscript:} 伪协议、
     * 事件处理器属性（{@code onerror=} / {@code onload=} 等）、危险 HTML 标签
     * （{@code <iframe>} / {@code <img>} / {@code <svg>} 等）、CSS {@code expression(}，
     * 以及形如 {@code <标签} / {@code </} / {@code <!--} 的通用 HTML 起始标记。</p>
     */
    private static final Pattern[] XSS_PATTERNS = {
            // <script ...> 或 </script>
            Pattern.compile("<\\s*/?\\s*script", Pattern.CASE_INSENSITIVE),
            // javascript: / vbscript: 伪协议
            Pattern.compile("(javascript|vbscript)\\s*:", Pattern.CASE_INSENSITIVE),
            // 事件处理器属性：onerror= onload= onclick= 等
            Pattern.compile("\\bon[a-z]+\\s*=", Pattern.CASE_INSENSITIVE),
            // 常见危险标签
            Pattern.compile("<\\s*(iframe|img|svg|body|object|embed|link|meta|style|audio|video|"
                    + "marquee|details|form|input|base)\\b", Pattern.CASE_INSENSITIVE),
            // CSS expression()
            Pattern.compile("expression\\s*\\(", Pattern.CASE_INSENSITIVE),
            // 通用 HTML 起始标记：< 紧跟字母 / 斜杠 / 叹号（如 <a 、</ 、<!--）。
            // 注意：HTML 解析器不将 "< b"（< 后带空格）识别为标签，故此处不允许 < 与标签名之间出现空白，
            // 以避免把 "a < b" 这类数学/普通文本误判为注入。
            Pattern.compile("<[a-z!/]", Pattern.CASE_INSENSITIVE),
    };

    private InputGuard() {
        throw new AssertionError("工具类禁止实例化");
    }

    /**
     * 长度校验：判断字符串长度是否不超过给定上限。
     *
     * <p>约定：{@code null} 视为长度 0，恒满足长度上限（“是否必填/非空”由 {@link #requireValid} 的
     * required 参数或上层 Bean Validation 决定，长度校验与必填校验职责分离）。</p>
     *
     * @param value     待校验字符串，允许为 {@code null}
     * @param maxLength 允许的最大长度（字符数），需 ≥ 0
     * @return 长度合法返回 {@code true}
     * @throws IllegalArgumentException 当 {@code maxLength} 为负
     */
    public static boolean isWithinLength(String value, int maxLength) {
        if (maxLength < 0) {
            throw new IllegalArgumentException("maxLength 不能为负");
        }
        return value == null || value.length() <= maxLength;
    }

    /**
     * 判断输入是否包含 SQL 注入特征。
     *
     * @param value 待检测字符串，允许为 {@code null}（返回 {@code false}）
     * @return 命中任一 SQL 注入特征返回 {@code true}
     */
    public static boolean containsSqlInjection(String value) {
        return matchesAny(value, SQL_PATTERNS);
    }

    /**
     * 判断输入是否包含 XSS（跨站脚本）特征。
     *
     * @param value 待检测字符串，允许为 {@code null}（返回 {@code false}）
     * @return 命中任一 XSS 特征返回 {@code true}
     */
    public static boolean containsCrossSiteScripting(String value) {
        return matchesAny(value, XSS_PATTERNS);
    }

    /**
     * 判断输入是否包含注入特征（SQL 注入或 XSS 之一）。
     *
     * @param value 待检测字符串，允许为 {@code null}（返回 {@code false}）
     * @return 命中任一注入特征返回 {@code true}
     */
    public static boolean containsInjection(String value) {
        return containsSqlInjection(value) || containsCrossSiteScripting(value);
    }

    /**
     * 综合安全判定：长度合法且不含任何注入特征。
     *
     * @param value     待校验字符串，允许为 {@code null}
     * @param maxLength 允许的最大长度
     * @return 长度合法且不含注入特征返回 {@code true}
     */
    public static boolean isSafe(String value, int maxLength) {
        return isWithinLength(value, maxLength) && !containsInjection(value);
    }

    /**
     * 综合安全判定（使用默认最大长度 {@link #DEFAULT_MAX_LENGTH}）。
     *
     * @param value 待校验字符串，允许为 {@code null}
     * @return 安全返回 {@code true}
     */
    public static boolean isSafe(String value) {
        return isSafe(value, DEFAULT_MAX_LENGTH);
    }

    /**
     * 校验外部输入（非必填）：长度超限或含注入特征时立即抛出 {@link ValidationException}（HTTP 400/1xxx），
     * 不进入后续业务处理（需求 26.8）。{@code null} 与空串视为合法（非必填）。
     *
     * @param fieldName 字段名（用于错误提示，便于调用方定位失败字段）
     * @param value     待校验值，允许为 {@code null}
     * @param maxLength 允许的最大长度
     * @throws ValidationException 当长度超限或含注入特征
     */
    public static void requireValid(String fieldName, String value, int maxLength) {
        requireValid(fieldName, value, maxLength, false);
    }

    /**
     * 校验外部输入：长度超限、含注入特征或（required 时）为空，均立即抛出 {@link ValidationException}
     * （HTTP 400/1xxx），不进入后续业务处理（需求 26.8）。
     *
     * @param fieldName 字段名（用于错误提示）
     * @param value     待校验值，允许为 {@code null}
     * @param maxLength 允许的最大长度
     * @param required  是否必填：为 {@code true} 时，{@code null} 或空白将被拒绝
     * @throws ValidationException 当为空（required）、长度超限或含注入特征
     */
    public static void requireValid(String fieldName, String value, int maxLength, boolean required) {
        String field = (fieldName == null || fieldName.isBlank()) ? "输入" : fieldName;
        if (value == null || value.isBlank()) {
            if (required) {
                throw new ValidationException(String.format("%s不能为空", field));
            }
            return;
        }
        if (!isWithinLength(value, maxLength)) {
            throw new ValidationException(
                    String.format("%s长度超出上限（最多 %d 个字符）", field, maxLength));
        }
        if (containsInjection(value)) {
            throw new ValidationException(String.format("%s包含非法字符或疑似注入内容", field));
        }
    }

    /**
     * 在给定模式集合中进行匹配（任一命中即返回 {@code true}）。
     *
     * @param value    待检测字符串
     * @param patterns 预编译模式集合
     * @return 命中任一模式返回 {@code true}；{@code value} 为空时返回 {@code false}
     */
    private static boolean matchesAny(String value, Pattern[] patterns) {
        if (value == null || value.isEmpty()) {
            return false;
        }
        for (Pattern pattern : patterns) {
            if (pattern.matcher(value).find()) {
                return true;
            }
        }
        return false;
    }
}
