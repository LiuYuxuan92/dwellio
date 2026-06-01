package com.rental.platform.common.config;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationContext;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * 启动配置自检（需求 27.7）。
 *
 * <p>应用就绪后校验全部「必填配置项」是否已提供（非空白）。若存在缺失：</p>
 * <ul>
 *   <li>打印缺失项的配置键与对应环境变量名；</li>
 *   <li>以非零退出码终止应用（{@code System.exit(1)}），避免以不完整配置对外提供服务。</li>
 * </ul>
 *
 * <p>校验在 {@link ApplicationReadyEvent} 触发，确保所有 PropertySource 已加载。开发态默认值
 * （如 {@code dev-only-*}）虽能让应用启动，但会被本检查识别为「使用了不安全默认值」并以 WARN 提示，
 * 生产部署应通过环境变量覆盖（见 {@code config/application-example.yml}）。</p>
 */
@Component
public class StartupConfigChecker {

    private static final Logger log = LoggerFactory.getLogger(StartupConfigChecker.class);

    /** 必填配置项：配置键 → 建议的环境变量名（用于缺失提示）。 */
    private static final String[][] REQUIRED = {
            {"spring.datasource.url", "DB_URL"},
            {"spring.datasource.username", "DB_USERNAME"},
            {"spring.data.redis.host", "REDIS_HOST"},
            {"platform.security.field-key", "PLATFORM_FIELD_KEY"},
            {"platform.security.jwt.secret", "PLATFORM_JWT_SECRET"}
    };

    /** 不安全的开发默认值前缀，命中则告警提示生产须覆盖。 */
    private static final String[] INSECURE_DEFAULTS = {"dev-only-"};

    private final Environment env;
    private final ApplicationContext context;

    public StartupConfigChecker(Environment env, ApplicationContext context) {
        this.env = env;
        this.context = context;
    }

    /**
     * 应用就绪后执行配置自检。
     *
     * @param event 应用就绪事件
     */
    @EventListener(ApplicationReadyEvent.class)
    public void check(ApplicationReadyEvent event) {
        List<String> missing = new ArrayList<>();
        for (String[] item : REQUIRED) {
            String key = item[0];
            String envName = item[1];
            String value = env.getProperty(key);
            if (value == null || value.isBlank()) {
                missing.add(key + "（环境变量 " + envName + "）");
            }
        }

        if (!missing.isEmpty()) {
            log.error("启动自检失败：以下必填配置项缺失，应用将终止启动：");
            missing.forEach(m -> log.error("  - 缺失：{}", m));
            log.error("请参考 config/application-example.yml 通过环境变量注入后重新启动。");
            // 以非零退出码终止（需求 27.7）
            int exitCode = org.springframework.boot.SpringApplication.exit(context, () -> 1);
            System.exit(exitCode == 0 ? 1 : exitCode);
            return;
        }

        // 安全告警：检测到不安全的开发默认密钥
        warnIfInsecure("platform.security.field-key");
        warnIfInsecure("platform.security.jwt.secret");
        log.info("启动自检通过：全部必填配置项已就绪。");
    }

    private void warnIfInsecure(String key) {
        String value = env.getProperty(key, "");
        for (String prefix : INSECURE_DEFAULTS) {
            if (value.startsWith(prefix)) {
                log.warn("安全告警：配置项 {} 正在使用开发默认值，生产环境必须通过环境变量覆盖为独立强随机值。", key);
            }
        }
    }
}
