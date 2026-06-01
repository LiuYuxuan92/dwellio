package com.rental.platform.common.exception;

import org.springframework.http.HttpStatus;

/**
 * 平台统一错误码。
 *
 * <p>每个错误码绑定一个业务码段与一个 HTTP 状态，集中映射设计文档「Error Handling - 统一错误模型」
 * 中定义的场景：</p>
 *
 * <table border="1">
 *   <caption>业务码段与 HTTP 状态映射</caption>
 *   <tr><th>场景</th><th>HTTP</th><th>业务码段</th></tr>
 *   <tr><td>参数格式/长度校验失败</td><td>400</td><td>1xxx</td></tr>
 *   <tr><td>未认证（令牌缺失/无效/过期）</td><td>401</td><td>2xxx</td></tr>
 *   <tr><td>权限不足</td><td>403</td><td>2xxx</td></tr>
 *   <tr><td>资源不存在/无权访问</td><td>404</td><td>3xxx</td></tr>
 *   <tr><td>非法状态流转</td><td>409</td><td>4xxx</td></tr>
 *   <tr><td>业务前置条件不满足</td><td>422</td><td>5xxx</td></tr>
 *   <tr><td>下游依赖超时/不可用</td><td>503</td><td>6xxx</td></tr>
 *   <tr><td>接口处理超时(&gt;5s)</td><td>504</td><td>6xxx</td></tr>
 *   <tr><td>服务器内部错误</td><td>500</td><td>9xxx</td></tr>
 * </table>
 *
 * <p>说明：{@code code == 0} 为成功，不属于任何错误码段。</p>
 *
 * <p>Requirements: 25.2（统一错误模型与超时映射）。</p>
 */
public enum ErrorCode {

    /** 参数格式/长度校验失败（400，1xxx）。 */
    VALIDATION_FAILED(1000, HttpStatus.BAD_REQUEST, "参数校验失败"),

    /** 未认证：令牌缺失、签名无效或已过期（401，2xxx）。 */
    UNAUTHORIZED(2000, HttpStatus.UNAUTHORIZED, "未认证或令牌无效"),

    /** 权限不足（403，2xxx）。 */
    FORBIDDEN(2100, HttpStatus.FORBIDDEN, "权限不足"),

    /** 资源不存在或无权访问（404，3xxx）。 */
    NOT_FOUND(3000, HttpStatus.NOT_FOUND, "资源不存在或无权访问"),

    /** 非法状态流转（409，4xxx）。 */
    ILLEGAL_TRANSITION(4000, HttpStatus.CONFLICT, "非法状态流转"),

    /** 幂等冲突：相同幂等键的请求正在处理中，重复并发提交（409，4xxx，需求 25.3）。 */
    IDEMPOTENCY_CONFLICT(4100, HttpStatus.CONFLICT, "请求正在处理中，请勿重复提交"),

    /** 业务前置条件不满足（422，5xxx）。 */
    BUSINESS_PRECONDITION(5000, HttpStatus.UNPROCESSABLE_ENTITY, "业务前置条件不满足"),

    /** 下游依赖超时或不可用（503，6xxx）。 */
    DEPENDENCY_UNAVAILABLE(6000, HttpStatus.SERVICE_UNAVAILABLE, "下游依赖不可用"),

    /** 接口处理超时，处理耗时超过约定阈值（504，6xxx）。 */
    GATEWAY_TIMEOUT(6500, HttpStatus.GATEWAY_TIMEOUT, "接口处理超时"),

    /** 服务器内部错误（500，9xxx）。 */
    INTERNAL_ERROR(9000, HttpStatus.INTERNAL_SERVER_ERROR, "服务器内部错误");

    /** 业务码（落在对应码段内）。 */
    private final int code;

    /** 对应的 HTTP 状态。 */
    private final HttpStatus httpStatus;

    /** 默认可读提示信息。 */
    private final String defaultMessage;

    ErrorCode(int code, HttpStatus httpStatus, String defaultMessage) {
        this.code = code;
        this.httpStatus = httpStatus;
        this.defaultMessage = defaultMessage;
    }

    /** @return 业务码。 */
    public int getCode() {
        return code;
    }

    /** @return 对应 HTTP 状态。 */
    public HttpStatus getHttpStatus() {
        return httpStatus;
    }

    /** @return 默认可读提示信息。 */
    public String getDefaultMessage() {
        return defaultMessage;
    }
}
