package com.rental.platform.common.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * traceId 生成过滤器：为每个进入 ApiService 的请求绑定唯一 traceId。
 *
 * <p>处理流程：</p>
 * <ol>
 *   <li>优先复用请求头 {@code X-Trace-Id}（上游网关/调用方透传），否则生成新的 UUID。</li>
 *   <li>绑定到 {@link TraceContext}（MDC），使本次请求全链路日志均带 traceId。</li>
 *   <li>回写响应头 {@code X-Trace-Id}，便于客户端与服务端日志对账。</li>
 *   <li>请求结束后清除 MDC，避免线程池复用导致 traceId 串号。</li>
 * </ol>
 *
 * <p>本过滤器以最高优先级运行，确保后续过滤器（鉴权、校验、访问日志）与异常处理器均可读取 traceId。</p>
 *
 * <p>Requirements: 25.2（统一响应包络含 traceId，每请求生成）。</p>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceIdFilter extends OncePerRequestFilter {

    /** 请求/响应头中透传 traceId 的字段名。 */
    public static final String TRACE_ID_HEADER = "X-Trace-Id";

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            String traceId = TraceContext.bind(request.getHeader(TRACE_ID_HEADER));
            response.setHeader(TRACE_ID_HEADER, traceId);
            filterChain.doFilter(request, response);
        } finally {
            TraceContext.clear();
        }
    }
}
