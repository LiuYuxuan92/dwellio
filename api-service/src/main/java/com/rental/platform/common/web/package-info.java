/**
 * 公共 Web 层组件包（common.web）。
 *
 * <p>提供贯穿所有接口的统一出入口能力：</p>
 * <ul>
 *   <li>{@link com.rental.platform.common.web.ApiResponse} - 统一响应包络 {@code {code,message,data,traceId}}。</li>
 *   <li>{@link com.rental.platform.common.web.TraceContext} - 基于 MDC 的 traceId 上下文。</li>
 *   <li>{@link com.rental.platform.common.web.TraceIdFilter} - 每请求生成/透传 traceId 的过滤器。</li>
 *   <li>{@link com.rental.platform.common.web.AccessLogFilter} - 访问日志过滤器（请求方/接口/时间/结果，需求 26.6）。</li>
 *   <li>{@link com.rental.platform.common.web.GlobalExceptionHandler} - 全局异常处理器，映射 HTTP 状态与业务码段。</li>
 * </ul>
 *
 * <p>Requirements: 25.2、26.6。</p>
 */
package com.rental.platform.common.web;
