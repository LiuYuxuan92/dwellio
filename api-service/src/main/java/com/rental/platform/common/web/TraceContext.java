package com.rental.platform.common.web;

import org.slf4j.MDC;

import java.util.UUID;

/**
 * 链路追踪上下文（traceId）。
 *
 * <p>每个请求生成一个唯一 traceId，写入 SLF4J 的 {@link MDC} 以便日志串联，并在统一响应包络中回填，
 * 便于排错与跨服务追踪。优先复用调用方透传的 traceId（如网关/上游已生成），否则生成新的 UUID。</p>
 *
 * <p>traceId 取 UUID 去掉连字符的 32 位十六进制字符串。</p>
 *
 * <p>Requirements: 25.2（统一响应包络含 traceId）。</p>
 */
public final class TraceContext {

    /** MDC 中存放 traceId 的键名，与日志 pattern 中的 {@code %X{traceId}} 对应。 */
    public static final String TRACE_ID_KEY = "traceId";

    private TraceContext() {
    }

    /**
     * 生成一个新的 traceId（32 位十六进制，无连字符）。
     *
     * @return 新生成的 traceId
     */
    public static String generate() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    /**
     * 将给定 traceId 绑定到当前线程的 MDC。
     *
     * @param traceId 要绑定的 traceId；为空时自动生成一个
     * @return 实际绑定的 traceId
     */
    public static String bind(String traceId) {
        String effective = (traceId == null || traceId.isBlank()) ? generate() : traceId.trim();
        MDC.put(TRACE_ID_KEY, effective);
        return effective;
    }

    /**
     * 若当前线程尚未绑定 traceId，则生成并绑定一个；否则复用已有的。
     *
     * @return 当前线程绑定的 traceId
     */
    public static String getOrCreate() {
        String current = MDC.get(TRACE_ID_KEY);
        if (current == null || current.isBlank()) {
            return bind(null);
        }
        return current;
    }

    /**
     * @return 当前线程已绑定的 traceId，未绑定时返回 {@code null}
     */
    public static String current() {
        return MDC.get(TRACE_ID_KEY);
    }

    /**
     * 清除当前线程绑定的 traceId（请求结束时调用，避免线程复用导致串号）。
     */
    public static void clear() {
        MDC.remove(TRACE_ID_KEY);
    }
}
