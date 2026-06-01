package com.rental.platform.common.web;

import java.io.IOException;
import java.security.Principal;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 访问日志过滤器：为<b>全部</b>接口请求记录一条访问日志（需求 26.6）。
 *
 * <p>每条日志至少包含：</p>
 * <ul>
 *   <li><b>请求方标识</b>（party）：优先取已认证主体（{@link HttpServletRequest#getUserPrincipal()}），
 *       否则取调用方标识头 {@code X-User-Id}，再否则为客户端 IP（{@code X-Forwarded-For} 首段或 remoteAddr），
 *       最终回退为 {@code anonymous}。</li>
 *   <li><b>接口标识</b>（interface）：HTTP 方法 + 请求路径（{@code requestURI}，<b>不含查询串</b>，避免泄露参数中的敏感值）。</li>
 *   <li><b>请求时间戳</b>（timestamp）：精确到秒（ISO-8601，平台统一时区）。</li>
 *   <li><b>结果状态</b>（status）：依据响应 HTTP 状态码判定 {@code SUCCESS}（&lt; 400）或 {@code FAILURE}（≥ 400）。</li>
 * </ul>
 * <p>同时附带 traceId（由 {@link TraceIdFilter} 绑定）与耗时（毫秒）便于排错，但二者非需求强制字段。</p>
 *
 * <h2>安全：避免敏感信息落日志</h2>
 * <p>本过滤器<b>绝不</b>记录请求体、查询字符串、{@code Authorization}/{@code Cookie} 等可能含令牌、密码或
 * PII 的内容；请求方标识仅记录账号 ID/IP 等非敏感标识，不记录手机号、身份证号等明文敏感字段
 * （此类字段的展示由 {@code MaskUtil} 脱敏）。</p>
 *
 * <h2>留存 ≥ 90 天（部署配置项）</h2>
 * <p>本过滤器负责<b>产生</b>访问日志；“保留不少于 90 天”属部署期日志配置职责（需求 26.6）。访问日志写入独立
 * logger {@value #ACCESS_LOGGER_NAME}，部署时应为其配置滚动归档与 ≥ 90 天的保留策略（如 Logback
 * {@code SizeAndTimeBasedRollingPolicy} + {@code maxHistory ≥ 90}，或采集到集中式日志/审计表并设定保留期）。</p>
 *
 * <p>本过滤器在 {@link TraceIdFilter} 之后运行（{@code HIGHEST_PRECEDENCE + 10}），确保日志带 traceId；
 * 采用 {@code finally} 块保证即使后续处理抛异常也会落一条访问日志。</p>
 *
 * <p>Requirements: 26.6。</p>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class AccessLogFilter extends OncePerRequestFilter {

    /** 访问日志专用 logger 名称（便于在 Logback 中单独配置滚动/保留策略）。 */
    public static final String ACCESS_LOGGER_NAME = "ACCESS_LOG";

    /** 调用方标识请求头（无登录态时由上游网关/客户端透传的业务账号标识）。 */
    public static final String USER_ID_HEADER = "X-User-Id";

    /** 标准代理转发头，用于取真实客户端 IP。 */
    public static final String FORWARDED_FOR_HEADER = "X-Forwarded-For";

    /** 请求方不可识别时的占位标识。 */
    public static final String ANONYMOUS = "anonymous";

    /** 成功结果状态文案。 */
    public static final String STATUS_SUCCESS = "SUCCESS";

    /** 失败结果状态文案。 */
    public static final String STATUS_FAILURE = "FAILURE";

    private static final Logger accessLog = LoggerFactory.getLogger(ACCESS_LOGGER_NAME);

    /** 秒级时间戳格式化器（ISO-8601，无毫秒）。 */
    private static final DateTimeFormatter TIMESTAMP_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    /** 平台统一时区，用于时间戳格式化（与 application.yml 的 platform.zone-id 一致）。 */
    private final ZoneId zoneId;

    /**
     * @param zoneIdValue 平台时区配置（{@code platform.zone-id}），缺省 {@code Asia/Shanghai}
     */
    public AccessLogFilter(@Value("${platform.zone-id:Asia/Shanghai}") String zoneIdValue) {
        this.zoneId = ZoneId.of(zoneIdValue);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        long startNanos = System.nanoTime();
        Instant requestTime = Instant.now();
        try {
            filterChain.doFilter(request, response);
        } finally {
            long costMillis = (System.nanoTime() - startNanos) / 1_000_000L;
            String line = formatLogLine(
                    resolveParty(request),
                    request.getMethod(),
                    request.getRequestURI(),
                    requestTime,
                    response.getStatus(),
                    TraceContext.current(),
                    costMillis);
            accessLog.info(line);
        }
    }

    /**
     * 依据 HTTP 状态码判定结果状态：&lt; 400 为成功，≥ 400 为失败。
     *
     * @param httpStatus 响应 HTTP 状态码
     * @return {@link #STATUS_SUCCESS} 或 {@link #STATUS_FAILURE}
     */
    public static String resolveStatus(int httpStatus) {
        return httpStatus < 400 ? STATUS_SUCCESS : STATUS_FAILURE;
    }

    /**
     * 构造访问日志文本行（纯函数，便于单元测试）。
     *
     * <p>格式：{@code party=<请求方> interface=<METHOD PATH> time=<ISO秒> status=<SUCCESS|FAILURE>
     * http=<状态码> trace=<traceId> cost=<毫秒>ms}。仅含非敏感字段。</p>
     *
     * @param party      请求方标识
     * @param method     HTTP 方法
     * @param path       请求路径（不含查询串）
     * @param requestTime 请求时间
     * @param httpStatus 响应 HTTP 状态码
     * @param traceId    链路追踪 ID，可为 {@code null}
     * @param costMillis 处理耗时（毫秒）
     * @return 访问日志文本行
     */
    public String formatLogLine(String party,
                                String method,
                                String path,
                                Instant requestTime,
                                int httpStatus,
                                String traceId,
                                long costMillis) {
        String time = TIMESTAMP_FORMATTER.format(requestTime.atZone(zoneId));
        return String.format(
                "party=%s interface=%s %s time=%s status=%s http=%d trace=%s cost=%dms",
                safe(party),
                safe(method),
                safe(path),
                time,
                resolveStatus(httpStatus),
                httpStatus,
                traceId == null ? "-" : traceId,
                costMillis);
    }

    /**
     * 解析请求方标识：已认证主体 &gt; {@code X-User-Id} 头 &gt; 客户端 IP &gt; {@code anonymous}。
     *
     * <p>仅返回账号 ID / IP 等非敏感标识，不涉及令牌或明文 PII。</p>
     *
     * @param request 当前请求
     * @return 请求方标识
     */
    private String resolveParty(HttpServletRequest request) {
        Principal principal = request.getUserPrincipal();
        if (principal != null && principal.getName() != null && !principal.getName().isBlank()) {
            return principal.getName();
        }
        String userId = request.getHeader(USER_ID_HEADER);
        if (userId != null && !userId.isBlank()) {
            return userId.trim();
        }
        String clientIp = resolveClientIp(request);
        return clientIp == null ? ANONYMOUS : clientIp;
    }

    /**
     * 取客户端 IP：优先 {@code X-Forwarded-For} 首段，否则 {@code remoteAddr}。
     *
     * @param request 当前请求
     * @return 客户端 IP，无法解析时返回 {@code null}
     */
    private static String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader(FORWARDED_FOR_HEADER);
        if (forwarded != null && !forwarded.isBlank()) {
            int comma = forwarded.indexOf(',');
            return (comma > 0 ? forwarded.substring(0, comma) : forwarded).trim();
        }
        String remote = request.getRemoteAddr();
        return (remote == null || remote.isBlank()) ? null : remote;
    }

    /**
     * 将字段中的空白/空值规整为占位符，避免日志列错位。
     *
     * @param value 原始值
     * @return 规整后的值（空时为 {@code -}）
     */
    private static String safe(String value) {
        return (value == null || value.isBlank()) ? "-" : value;
    }
}
