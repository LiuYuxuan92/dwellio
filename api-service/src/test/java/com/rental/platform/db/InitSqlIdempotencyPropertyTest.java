package com.rental.platform.db;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicLong;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Example;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * {@code db/init.sql} 初始化脚本幂等性的属性测试。
 *
 * <p>对应设计文档正确性属性 <b>Property 42：初始化脚本幂等</b>，校验需求 <b>27.2</b>：在同一目标数据库上
 * 连续执行初始化脚本 N（≥1）次后的库结构与初始数据，与执行 1 次的结果一致，且执行过程不报错、不产生
 * 重复字典/角色/权限数据。</p>
 *
 * <p><b>执行引擎与环境约束（重要）：</b>本环境<strong>不具备可用的 MySQL 服务器</strong>（无 mysql
 * 客户端、无 docker / TestContainers）。因此本测试采用 <strong>H2 1.4.200 内存数据库的
 * {@code MODE=MySQL} 兼容模式</strong>作为执行引擎，在内存中真实地<strong>装载并执行脚本</strong>，
 * 而非静态解析。脚本中与幂等性无关的 MySQL 8.x 方言外壳（{@code ENGINE=}/{@code CHARSET}/
 * {@code COLLATE}、{@code COMMENT}、{@code ON UPDATE CURRENT_TIMESTAMP}、{@code CREATE DATABASE}/
 * {@code USE}、{@code TINYINT(1)}、{@code JSON}）由 {@link MySqlToH2Translator} 在<strong>测试侧</strong>
 * 规范化为 H2 等价形式；构成幂等性的两项核心机制 —— {@code CREATE TABLE IF NOT EXISTS} 与
 * {@code INSERT IGNORE}（含 {@code INSERT IGNORE ... SELECT}）—— 保持原样且经验证在 H2 MySQL 模式下
 * 语义与 MySQL 一致。{@code db/init.sql} <strong>本身不被修改</strong>。</p>
 *
 * <p><b>断言策略：</b>对每个生成的 N，在一个全新的内存库上连续执行脚本 N 次，采集结构 + 数据快照
 * （表集合、各表列定义、各表索引结构、各表行数），断言其与"在另一全新内存库上仅执行 1 次"的参照快照
 * <strong>完全一致</strong>。这同时覆盖三层语义：(1) 结构不漂移；(2) 不报错；(3) 字典/角色/权限等
 * 种子数据不因重复执行而膨胀。</p>
 */
class InitSqlIdempotencyPropertyTest {

    /** H2 内存库 URL 模板：MySQL 兼容模式 + 标识符转小写（与脚本中反引号小写标识符一致）。 */
    private static final String H2_URL_TEMPLATE =
            "jdbc:h2:mem:%s;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=0";

    /** 为每个独立内存库生成唯一名，避免并发/多次迭代之间相互污染。 */
    private static final AtomicLong DB_SEQ = new AtomicLong();

    /** 规范化后的可执行语句列表（脚本文本在类加载时读取一次）。 */
    private static final List<String> TRANSLATED_STATEMENTS =
            MySqlToH2Translator.translate(readInitSql());

    /** "仅执行 1 次"的参照快照（懒加载、缓存，供所有属性迭代复用）。 */
    private static volatile String referenceSnapshot;

    /**
     * 重复次数生成器：N ∈ [1, 5]。脚本执行需真实建表/写库，故以有界的小范围 N 兼顾覆盖度与运行时长；
     * jqwik 自动将端点 1 与 5 纳入 edge cases。
     */
    @Provide
    Arbitrary<Integer> repeatCounts() {
        return Arbitraries.integers().between(1, 5);
    }

    // Feature: house-rental-platform, Property 42: 初始化脚本幂等——对任意次数 N ≥ 1，在同一目标数据库上连续执行初始化脚本 N 次后的库结构与初始数据，与执行 1 次的结果一致，且执行过程不报错、不产生重复字典/角色/权限数据。
    @Property(tries = 30)
    void executingScriptNTimes_yieldsSameSchemaAndSeedData_asExecutingOnce(
            @ForAll("repeatCounts") int n) {

        String snapshotAfterN = runScriptTimesAndSnapshot(n);

        // 幂等核心断言：执行 N 次的结构+数据快照与执行 1 次完全一致（含表、列、索引、行数）。
        assertThat(snapshotAfterN).isEqualTo(referenceSnapshot());
    }

    // ---------------------------------------------------------------------
    // 示例 / 边界单元测试（补充属性测试，固定具体预期值作为独立 oracle）
    // ---------------------------------------------------------------------

    /** 执行 1 次：建出全部 28 张业务表，且种子数据计数符合脚本预期。 */
    @Example
    void singleRun_createsAllTables_withExpectedSeedCounts() {
        Map<String, Integer> rowCounts = new TreeMap<>();
        List<String> tables = new ArrayList<>();
        withFreshDb(conn -> {
            executeScriptOnce(conn);
            tables.addAll(listTables(conn));
            for (String t : tables) {
                rowCounts.put(t, countRows(conn, t));
            }
        });

        assertThat(tables).hasSize(28);
        // 种子数据：5 角色、34 权限、68 角色-权限关联、3 盈利项类别。
        assertThat(rowCounts).containsEntry("role", 5);
        assertThat(rowCounts).containsEntry("permission", 34);
        assertThat(rowCounts).containsEntry("role_permission", 68);
        assertThat(rowCounts).containsEntry("revenue_category", 3);
    }

    /** 执行 3 次：种子数据计数与执行 1 次完全相同（不产生重复字典/角色/权限）。 */
    @Example
    void threeRuns_doNotDuplicateSeedData() {
        Map<String, Integer> once = seedCountsAfter(1);
        Map<String, Integer> thrice = seedCountsAfter(3);
        assertThat(thrice).isEqualTo(once);
    }

    // ---------------------------------------------------------------------
    // 内部工具
    // ---------------------------------------------------------------------

    /** 懒加载并缓存"仅执行 1 次"的参照快照。 */
    private static String referenceSnapshot() {
        String snap = referenceSnapshot;
        if (snap == null) {
            synchronized (InitSqlIdempotencyPropertyTest.class) {
                if (referenceSnapshot == null) {
                    referenceSnapshot = runScriptTimesAndSnapshot(1);
                }
                snap = referenceSnapshot;
            }
        }
        return snap;
    }

    private Map<String, Integer> seedCountsAfter(int n) {
        Map<String, Integer> counts = new TreeMap<>();
        withFreshDb(conn -> {
            for (int i = 0; i < n; i++) {
                executeScriptOnce(conn);
            }
            for (String seedTable : List.of("role", "permission", "role_permission", "revenue_category")) {
                counts.put(seedTable, countRows(conn, seedTable));
            }
        });
        return counts;
    }

    /** 在一个全新内存库上连续执行脚本 n 次，返回结构+数据快照。 */
    private static String runScriptTimesAndSnapshot(int n) {
        StringBuilder[] holder = new StringBuilder[1];
        withFreshDb(conn -> {
            for (int i = 0; i < n; i++) {
                executeScriptOnce(conn);
            }
            holder[0] = new StringBuilder(snapshot(conn));
        });
        return holder[0].toString();
    }

    /** 以唯一名打开一个全新 H2 内存库，执行 work，结束后关闭（连接关闭即销毁内存库）。 */
    private static void withFreshDb(DbWork work) {
        String dbName = "idemp_" + DB_SEQ.incrementAndGet() + "_" + System.nanoTime();
        String url = String.format(H2_URL_TEMPLATE, dbName);
        try (Connection conn = DriverManager.getConnection(url, "sa", "")) {
            work.run(conn);
        } catch (SQLException e) {
            throw new AssertionError("在 H2(MySQL 模式) 上执行初始化脚本失败：" + e.getMessage(), e);
        }
    }

    /** 顺序执行规范化后的全部语句一次；任何语句报错都会使测试失败（验证"执行过程不报错"）。 */
    private static void executeScriptOnce(Connection conn) throws SQLException {
        int index = 0;
        for (String sql : TRANSLATED_STATEMENTS) {
            index++;
            try (Statement st = conn.createStatement()) {
                st.execute(sql);
            } catch (SQLException e) {
                throw new SQLException("第 " + index + " 条语句执行失败：" + firstLine(sql)
                        + " -> " + e.getMessage(), e);
            }
        }
    }

    /**
     * 采集库快照（确定性、可比较）：
     * 表集合 → 每表列定义（名/类型/可空/序号，<b>不含默认值</b>以规避 AUTO_INCREMENT 随机序列名）
     * → 每表索引结构（唯一性 + 主键标志 + 有序列集合，<b>不依赖自动生成的索引名</b>）→ 每表行数。
     */
    private static String snapshot(Connection conn) throws SQLException {
        StringBuilder sb = new StringBuilder();
        List<String> tables = listTables(conn);
        sb.append("TABLES(").append(tables.size()).append("):\n");
        for (String table : tables) {
            sb.append("== ").append(table).append(" ==\n");
            sb.append("  COLUMNS:\n");
            for (String col : columnSignatures(conn, table)) {
                sb.append("    ").append(col).append('\n');
            }
            sb.append("  INDEXES:\n");
            for (String idx : indexSignatures(conn, table)) {
                sb.append("    ").append(idx).append('\n');
            }
            sb.append("  ROWS: ").append(countRows(conn, table)).append('\n');
        }
        return sb.toString();
    }

    private static List<String> listTables(Connection conn) throws SQLException {
        List<String> tables = new ArrayList<>();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(
                     "SELECT table_name FROM information_schema.tables "
                             + "WHERE table_type = 'TABLE' ORDER BY table_name")) {
            while (rs.next()) {
                tables.add(rs.getString(1));
            }
        }
        return tables;
    }

    private static List<String> columnSignatures(Connection conn, String table) throws SQLException {
        List<String> cols = new ArrayList<>();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(
                     "SELECT ordinal_position, column_name, type_name, is_nullable "
                             + "FROM information_schema.columns "
                             + "WHERE table_name = '" + table + "' "
                             + "ORDER BY ordinal_position")) {
            while (rs.next()) {
                cols.add(rs.getInt("ordinal_position") + ":" + rs.getString("column_name")
                        + " " + rs.getString("type_name")
                        + " nullable=" + rs.getString("is_nullable"));
            }
        }
        return cols;
    }

    /**
     * 索引结构签名：按索引名分组聚合其有序列，再以"唯一性|主键|列序列"表示，最后按该表示<b>排序</b>，
     * 从而与自动生成的索引名无关，仅反映结构本身。
     */
    private static List<String> indexSignatures(Connection conn, String table) throws SQLException {
        // index_name -> (nonUnique, primaryKey, ordered columns)
        Map<String, boolean[]> flags = new LinkedHashMap<>();
        Map<String, TreeMap<Integer, String>> columnsByIndex = new LinkedHashMap<>();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(
                     "SELECT index_name, non_unique, primary_key, ordinal_position, column_name "
                             + "FROM information_schema.indexes "
                             + "WHERE table_name = '" + table + "'")) {
            while (rs.next()) {
                String indexName = rs.getString("index_name");
                flags.putIfAbsent(indexName,
                        new boolean[]{rs.getBoolean("non_unique"), rs.getBoolean("primary_key")});
                columnsByIndex.computeIfAbsent(indexName, k -> new TreeMap<>())
                        .put(rs.getInt("ordinal_position"), rs.getString("column_name"));
            }
        }
        List<String> signatures = new ArrayList<>();
        for (Map.Entry<String, TreeMap<Integer, String>> e : columnsByIndex.entrySet()) {
            boolean[] f = flags.get(e.getKey());
            boolean unique = !f[0];
            boolean primaryKey = f[1];
            signatures.add("unique=" + unique + " pk=" + primaryKey
                    + " cols=" + String.join(",", e.getValue().values()));
        }
        signatures.sort(String::compareTo);
        return signatures;
    }

    private static int countRows(Connection conn, String table) {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM `" + table + "`")) {
            rs.next();
            return rs.getInt(1);
        } catch (SQLException e) {
            throw new AssertionError("统计表 " + table + " 行数失败：" + e.getMessage(), e);
        }
    }

    private static String firstLine(String sql) {
        String trimmed = sql.trim();
        int nl = trimmed.indexOf('\n');
        return nl < 0 ? trimmed : trimmed.substring(0, nl);
    }

    /** 定位 {@code db/init.sql}：从模块工作目录向上若干层探测，兼容不同的运行目录。 */
    private static String readInitSql() {
        List<Path> candidates = List.of(
                Paths.get("..", "db", "init.sql"),
                Paths.get("db", "init.sql"),
                Paths.get("..", "..", "db", "init.sql"));
        for (Path candidate : candidates) {
            if (Files.isRegularFile(candidate)) {
                try {
                    return new String(Files.readAllBytes(candidate), StandardCharsets.UTF_8);
                } catch (IOException e) {
                    throw new UncheckedIOException("读取初始化脚本失败：" + candidate.toAbsolutePath(), e);
                }
            }
        }
        throw new IllegalStateException(
                "未找到 db/init.sql（已尝试相对路径 ../db、db、../../db）。当前工作目录："
                        + Paths.get("").toAbsolutePath());
    }

    /** 受检异常友好的数据库操作回调。 */
    @FunctionalInterface
    private interface DbWork {
        void run(Connection conn) throws SQLException;
    }
}
