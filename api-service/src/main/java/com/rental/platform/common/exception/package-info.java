/**
 * 公共领域异常包（common.exception）。
 *
 * <p>定义业务异常基类 {@link com.rental.platform.common.exception.BusinessException} 与一组按
 * HTTP 语义划分的领域异常子类，配合 {@link com.rental.platform.common.exception.ErrorCode} 集中映射
 * 设计文档「Error Handling - 统一错误模型」中的业务码段与 HTTP 状态。</p>
 *
 * <p>异常类型与映射：</p>
 * <ul>
 *   <li>{@link com.rental.platform.common.exception.ValidationException} - 400 / 1xxx</li>
 *   <li>{@link com.rental.platform.common.exception.UnauthorizedException} - 401 / 2xxx</li>
 *   <li>{@link com.rental.platform.common.exception.ForbiddenException} - 403 / 2xxx</li>
 *   <li>{@link com.rental.platform.common.exception.ResourceNotFoundException} - 404 / 3xxx</li>
 *   <li>{@link com.rental.platform.common.exception.IllegalTransitionException} - 409 / 4xxx</li>
 *   <li>{@link com.rental.platform.common.exception.BusinessPreconditionException} - 422 / 5xxx</li>
 *   <li>{@link com.rental.platform.common.exception.DependencyUnavailableException} - 503 / 6xxx</li>
 *   <li>{@link com.rental.platform.common.exception.ProcessingTimeoutException} - 504 / 6xxx</li>
 * </ul>
 *
 * <p>Requirements: 25.2。</p>
 */
package com.rental.platform.common.exception;
