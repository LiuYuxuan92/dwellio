package com.rental.platform.common.config;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.TimeZone;

/**
 * 全局 Jackson 序列化配置。
 *
 * <p>统一三件事，保证跨端数据表示一致：</p>
 * <ul>
 *   <li>统一时区：服务端使用 {@link PlatformTimeConfig#PLATFORM_ZONE_ID}（Asia/Shanghai）。</li>
 *   <li>ISO-8601 时间序列化：{@link LocalDateTime} 以 {@code yyyy-MM-dd'T'HH:mm:ss} 格式输出，精确到秒。</li>
 *   <li>全局 BigDecimal 序列化：金额统一保留 2 位小数（HALF_UP），避免 {@code 10} 与 {@code 10.00} 的歧义。</li>
 * </ul>
 *
 * <p>说明：金额作为 JSON 数值输出且保留标度 2（如 {@code 10.00}），与需求中大量的 0.01 元精度约束一致。</p>
 */
@Configuration
public class JacksonConfig {

    /** ISO-8601 日期时间格式，精确到秒。 */
    public static final DateTimeFormatter ISO_DATETIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    /** 金额统一标度（小数位数）。 */
    public static final int MONEY_SCALE = 2;

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer platformJacksonCustomizer() {
        return builder -> {
            // 统一时区
            builder.timeZone(TimeZone.getTimeZone(PlatformTimeConfig.PLATFORM_ZONE_ID));

            // ISO-8601 时间序列化/反序列化（精确到秒）
            JavaTimeModule javaTimeModule = new JavaTimeModule();
            javaTimeModule.addSerializer(LocalDateTime.class, new LocalDateTimeSerializer(ISO_DATETIME));
            javaTimeModule.addDeserializer(LocalDateTime.class, new LocalDateTimeDeserializer(ISO_DATETIME));
            builder.modules(javaTimeModule, bigDecimalModule());

            // 时间戳不写为纪元毫秒数，使用 ISO 文本
            builder.featuresToDisable(
                    com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        };
    }

    /**
     * 全局 BigDecimal 序列化模块：输出前统一 setScale(2, HALF_UP)。
     */
    public static SimpleModule bigDecimalModule() {
        SimpleModule module = new SimpleModule("PlatformBigDecimalModule");
        module.addSerializer(BigDecimal.class, new TwoScaleBigDecimalSerializer());
        return module;
    }

    /**
     * 将 BigDecimal 以保留 2 位小数（HALF_UP）的数值形式输出。
     */
    public static class TwoScaleBigDecimalSerializer extends JsonSerializer<BigDecimal> {
        @Override
        public void serialize(BigDecimal value, JsonGenerator gen, SerializerProvider provider) throws IOException {
            if (value == null) {
                gen.writeNull();
                return;
            }
            gen.writeNumber(value.setScale(MONEY_SCALE, RoundingMode.HALF_UP));
        }
    }
}
