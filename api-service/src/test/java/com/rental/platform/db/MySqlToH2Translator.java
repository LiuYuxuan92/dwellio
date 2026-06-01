package com.rental.platform.db;

import java.util.ArrayList;
import java.util.List;

/**
 * 仅供测试使用的 MySQL → H2(MySQL 兼容模式) 脚本规范化器。
 *
 * <p><b>背景与定位：</b>本类<strong>不修改</strong> {@code db/init.sql}，仅在
 * {@link InitSqlIdempotencyPropertyTest} 内部把 MySQL 8.x 专用 DDL 规范化为 H2 1.4.200 在
 * {@code MODE=MySQL} 下可解析的等价形式，以便在<strong>无可用 MySQL 服务器</strong>的环境中
 * 验证初始化脚本的幂等性（Property 42 / 需求 27.2）。</p>
 *
 * <p><b>翻译只触及与幂等性无关的"方言外壳"</b>，刻意保留两项构成幂等性的核心机制不变：</p>
 * <ul>
 *   <li>{@code CREATE TABLE IF NOT EXISTS}——重复执行时表已存在即整体跳过；</li>
 *   <li>{@code INSERT IGNORE}（含 {@code INSERT IGNORE ... SELECT}）——重复执行时被唯一键忽略。</li>
 * </ul>
 * 经验证，H2 1.4.200 的 MySQL 模式对以上两种机制的语义与 MySQL 一致，因此对幂等性的断言是可信的。
 *
 * <p><b>规范化规则（仅剥离/替换 H2 无法解析的 MySQL 方言外壳）：</b></p>
 * <ol>
 *   <li>删除 {@code --} 行注释；</li>
 *   <li>删除 {@code SET NAMES ...} / {@code SET FOREIGN_KEY_CHECKS ...} 会话语句；</li>
 *   <li>删除 {@code CREATE DATABASE ...} 与 {@code USE ...}（H2 内存库无需建库/切库）；</li>
 *   <li>删除列级与表级 {@code COMMENT '...'} / {@code COMMENT='...'}（不影响结构与数据）；</li>
 *   <li>删除 {@code ON UPDATE CURRENT_TIMESTAMP}（H2 不支持该子句，且与幂等无关）；</li>
 *   <li>删除表选项 {@code ENGINE=...} / {@code DEFAULT CHARSET=...} / {@code COLLATE=...}；</li>
 *   <li>{@code TINYINT(1)} → {@code TINYINT}；{@code JSON} → {@code CLOB}（H2 1.4.200 等价存储）。</li>
 * </ol>
 */
final class MySqlToH2Translator {

    private MySqlToH2Translator() {
    }

    /**
     * 将整段 MySQL 初始化脚本规范化并切分为可在 H2(MySQL 模式) 上逐条执行的语句列表。
     *
     * @param mysqlScript 原始 {@code db/init.sql} 文本
     * @return 规范化后、按 {@code ;} 切分、去除空白项的可执行语句列表（保持原始顺序）
     */
    static List<String> translate(String mysqlScript) {
        String s = stripLineComments(mysqlScript);

        // 会话/建库/切库语句：H2 内存库不需要
        s = s.replaceAll("(?i)SET\\s+NAMES[^;]*;", "");
        s = s.replaceAll("(?i)SET\\s+FOREIGN_KEY_CHECKS[^;]*;", "");
        s = s.replaceAll("(?i)CREATE\\s+DATABASE[^;]*;", "");
        s = s.replaceAll("(?i)USE\\s+[^;]*;", "");

        // 列级 COMMENT '...' 与表级 COMMENT='...'（脚本内注释串不含单引号）
        s = s.replaceAll("(?i)COMMENT\\s*=?\\s*'[^']*'", "");

        // H2 不支持的列子句（与幂等性无关）
        s = s.replaceAll("(?i)ON\\s+UPDATE\\s+CURRENT_TIMESTAMP", "");

        // 表选项：存储引擎/字符集/排序规则
        s = s.replaceAll("(?i)ENGINE\\s*=\\s*\\w+", "");
        s = s.replaceAll("(?i)DEFAULT\\s+CHARSET\\s*=\\s*\\w+", "");
        s = s.replaceAll("(?i)COLLATE\\s*=\\s*\\w+", "");

        // 类型映射：H2 1.4.200 等价类型
        s = s.replaceAll("(?i)TINYINT\\s*\\(\\s*\\d+\\s*\\)", "TINYINT");
        s = s.replaceAll("(?i)\\bJSON\\b", "CLOB");

        List<String> statements = new ArrayList<>();
        for (String part : s.split(";")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                statements.add(trimmed);
            }
        }
        return statements;
    }

    /** 删除每行中 {@code --} 起始到行尾的注释（脚本内字符串不含 {@code --} 序列）。 */
    private static String stripLineComments(String script) {
        StringBuilder sb = new StringBuilder();
        for (String line : script.split("\n", -1)) {
            int comment = line.indexOf("--");
            if (comment >= 0) {
                line = line.substring(0, comment);
            }
            sb.append(line).append('\n');
        }
        return sb.toString();
    }
}
