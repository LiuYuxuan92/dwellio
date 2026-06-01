package com.rental.platform.common.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 全局 Jackson 序列化配置单元测试。
 *
 * <p>验证本任务（1.1）引入的核心功能逻辑：BigDecimal 统一保留 2 位小数、
 * LocalDateTime 以 ISO-8601（精确到秒）序列化、统一时区生效。</p>
 */
class JacksonConfigTest {

    /**
     * 复用生产配置构建 ObjectMapper：等价于 Spring Boot 应用 Jackson2ObjectMapperBuilderCustomizer 后的效果。
     */
    private ObjectMapper buildMapper() {
        Jackson2ObjectMapperBuilder builder = new Jackson2ObjectMapperBuilder();
        new JacksonConfig().platformJacksonCustomizer().customize(builder);
        return builder.build();
    }

    @Test
    @DisplayName("BigDecimal 序列化保留 2 位小数：整数补零")
    void bigDecimalSerializesWithTwoDecimals() throws Exception {
        ObjectMapper mapper = buildMapper();
        String json = mapper.writeValueAsString(new BigDecimal("10"));
        assertEquals("10.00", json);
    }

    @Test
    @DisplayName("BigDecimal 序列化保留 2 位小数：多余小数位按 HALF_UP 进位")
    void bigDecimalSerializesWithHalfUpRounding() throws Exception {
        ObjectMapper mapper = buildMapper();
        assertEquals("1.24", mapper.writeValueAsString(new BigDecimal("1.235")));
        assertEquals("1.23", mapper.writeValueAsString(new BigDecimal("1.234")));
    }

    @Test
    @DisplayName("LocalDateTime 以 ISO-8601（精确到秒）序列化为字符串")
    void localDateTimeSerializesAsIso8601() throws Exception {
        ObjectMapper mapper = buildMapper();
        LocalDateTime dt = LocalDateTime.of(2026, 1, 20, 9, 30, 15);
        String json = mapper.writeValueAsString(dt);
        assertEquals("\"2026-01-20T09:30:15\"", json);
    }

    @Test
    @DisplayName("ISO-8601 字符串可反序列化回 LocalDateTime（往返一致）")
    void localDateTimeRoundTrips() throws Exception {
        ObjectMapper mapper = buildMapper();
        LocalDateTime dt = LocalDateTime.of(2026, 1, 20, 9, 30, 15);
        String json = mapper.writeValueAsString(dt);
        LocalDateTime back = mapper.readValue(json, LocalDateTime.class);
        assertEquals(dt, back);
    }

    @Test
    @DisplayName("时间不被序列化为纪元时间戳数值")
    void datesAreNotWrittenAsTimestamps() throws Exception {
        ObjectMapper mapper = buildMapper();
        String json = mapper.writeValueAsString(LocalDateTime.of(2026, 1, 20, 9, 30, 15));
        assertTrue(json.startsWith("\""), "时间应序列化为 ISO 文本而非数值，实际为: " + json);
    }
}
