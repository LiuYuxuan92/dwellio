/**
 * 公共基础模块（common）领域包。
 *
 * <p>职责：统一响应包络、全局异常处理、金额工具、分页排序组件、网关横切关注点
 * （鉴权、幂等、校验、访问日志）、序列化与时区配置等跨领域共享能力。</p>
 *
 * <p>子包约定：config（配置）、web（响应包络/异常处理）、util（工具）、
 * security（加密脱敏）、pagination（分页排序）。</p>
 */
package com.rental.platform.common;
