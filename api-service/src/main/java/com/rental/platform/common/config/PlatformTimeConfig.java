package com.rental.platform.common.config;

import jakarta.annotation.PostConstruct;
import org.springframework.context.annotation.Configuration;

import java.time.ZoneId;
import java.util.TimeZone;

/**
 * 平台统一时区配置。
 *
 * <p>服务端统一使用 Asia/Shanghai 时区，保证带看时间窗（需求 3.1）、结算周期（自然月，
 * 需求 16.1/22.2）、审计时间戳（需求 9.8/13.5/21.7）等时间相关业务在所有节点上语义一致。</p>
 */
@Configuration
public class PlatformTimeConfig {

    /** 平台统一时区标识。 */
    public static final String PLATFORM_ZONE_ID = "Asia/Shanghai";

    /** 平台统一时区。 */
    public static final ZoneId ZONE = ZoneId.of(PLATFORM_ZONE_ID);

    /**
     * 在 JVM 启动早期固定默认时区，避免依赖宿主机时区导致的时间偏移。
     */
    @PostConstruct
    public void initDefaultTimeZone() {
        TimeZone.setDefault(TimeZone.getTimeZone(PLATFORM_ZONE_ID));
    }
}
