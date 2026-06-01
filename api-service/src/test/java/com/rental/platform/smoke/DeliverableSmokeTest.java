package com.rental.platform.smoke;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.Test;

/**
 * 交付物完整性冒烟测试（任务 22.5，需求 27.1/27.3/27.8）。
 *
 * <p>校验工作区交付物齐备：三端源码目录存在、配置示例含必填占位符、初始化脚本具备幂等标记、
 * 部署文档章节齐全。本测试不连接外部资源，仅做文件级断言。</p>
 *
 * <p>说明：测试运行目录为 api-service（Maven 模块），故以上溯一级定位工作区根。</p>
 */
class DeliverableSmokeTest {

    /** 工作区根目录（api-service 的上级）。 */
    private static Path workspaceRoot() {
        Path moduleDir = Paths.get("").toAbsolutePath();
        // 运行目录通常为 .../租赁业务平台/api-service
        if (moduleDir.getFileName() != null && "api-service".equals(moduleDir.getFileName().toString())) {
            return moduleDir.getParent();
        }
        return moduleDir;
    }

    private static String readIfExists(Path p) throws IOException {
        return Files.exists(p) ? Files.readString(p, StandardCharsets.UTF_8) : "";
    }

    @Test
    void threeDeliverableModules_exist() {
        Path root = workspaceRoot();
        assertThat(Files.isDirectory(root.resolve("api-service"))).as("后端工程存在").isTrue();
        assertThat(Files.isDirectory(root.resolve("admin-portal"))).as("管理后台工程存在").isTrue();
        assertThat(Files.isDirectory(root.resolve("miniprogram"))).as("小程序工程存在").isTrue();
        assertThat(Files.isDirectory(root.resolve("db"))).as("数据库脚本目录存在").isTrue();
    }

    @Test
    void configExample_containsRequiredPlaceholders() throws IOException {
        Path example = workspaceRoot().resolve("config/application-example.yml");
        String content = readIfExists(example);
        assertThat(content).as("配置示例存在").isNotBlank();
        // 必填占位符齐全（需求 27.3）
        assertThat(content).contains("${DB_URL}");
        assertThat(content).contains("${DB_USERNAME}");
        assertThat(content).contains("${REDIS_HOST}");
        assertThat(content).contains("${PLATFORM_FIELD_KEY}");
        assertThat(content).contains("${PLATFORM_JWT_SECRET}");
    }

    @Test
    void initSql_isIdempotent() throws IOException {
        Path initSql = workspaceRoot().resolve("db/init.sql");
        String content = readIfExists(initSql);
        assertThat(content).as("init.sql 存在").isNotBlank();
        // 幂等标记（需求 27.2）
        assertThat(content).contains("CREATE TABLE IF NOT EXISTS");
        assertThat(content).contains("INSERT IGNORE");
    }

    @Test
    void deploymentDoc_hasRequiredSections() throws IOException {
        Path doc = workspaceRoot().resolve("docs/DEPLOYMENT.md");
        String content = readIfExists(doc);
        assertThat(content).as("部署文档存在").isNotBlank();
        // 章节齐全（需求 27.4）
        assertThat(content).contains("环境依赖");
        assertThat(content).contains("数据库初始化");
        assertThat(content).contains("核心业务流程检查清单");
    }
}
