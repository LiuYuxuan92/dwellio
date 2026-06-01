package com.rental.platform.common.web;

import com.rental.platform.common.exception.ErrorCode;

/**
 * 统一响应包络 {@code {code, message, data, traceId}}。
 *
 * <p>所有接口统一返回该结构：</p>
 * <ul>
 *   <li>{@code code}：业务码，{@code 0} 表示成功，非 {@code 0} 为对应错误码段（见 {@link ErrorCode}）。</li>
 *   <li>{@code message}：可读提示信息。</li>
 *   <li>{@code data}：业务数据，错误时通常为 {@code null}。</li>
 *   <li>{@code traceId}：链路追踪 ID，用于日志串联与排错。</li>
 * </ul>
 *
 * <p>设计文档约定示例：{@code { "code": 0, "message": "ok", "data": {}, "traceId": "..." }}。</p>
 *
 * <p>Requirements: 25.2。</p>
 *
 * @param <T> 业务数据类型
 */
public class ApiResponse<T> {

    /** 成功业务码。 */
    public static final int SUCCESS_CODE = 0;

    /** 成功默认提示。 */
    public static final String SUCCESS_MESSAGE = "ok";

    private int code;

    private String message;

    private T data;

    private String traceId;

    /** 无参构造，供序列化框架使用。 */
    public ApiResponse() {
    }

    /**
     * 全参构造。
     *
     * @param code    业务码
     * @param message 可读提示
     * @param data    业务数据
     * @param traceId 链路追踪 ID
     */
    public ApiResponse(int code, String message, T data, String traceId) {
        this.code = code;
        this.message = message;
        this.data = data;
        this.traceId = traceId;
    }

    /**
     * 构造成功响应（带数据），traceId 取当前线程上下文（不存在则生成）。
     *
     * @param data 业务数据
     * @param <T>  数据类型
     * @return 成功响应包络
     */
    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(SUCCESS_CODE, SUCCESS_MESSAGE, data, TraceContext.getOrCreate());
    }

    /**
     * 构造成功响应（无数据），traceId 取当前线程上下文（不存在则生成）。
     *
     * @param <T> 数据类型
     * @return 成功响应包络
     */
    public static <T> ApiResponse<T> success() {
        return success(null);
    }

    /**
     * 构造错误响应（基于错误码默认提示），traceId 取当前线程上下文（不存在则生成）。
     *
     * @param errorCode 错误码
     * @param <T>       数据类型
     * @return 错误响应包络
     */
    public static <T> ApiResponse<T> error(ErrorCode errorCode) {
        return error(errorCode, errorCode.getDefaultMessage());
    }

    /**
     * 构造错误响应（自定义提示），traceId 取当前线程上下文（不存在则生成）。
     *
     * @param errorCode 错误码
     * @param message   可读提示
     * @param <T>       数据类型
     * @return 错误响应包络
     */
    public static <T> ApiResponse<T> error(ErrorCode errorCode, String message) {
        return new ApiResponse<>(errorCode.getCode(), message, null, TraceContext.getOrCreate());
    }

    /**
     * 构造错误响应（自定义业务码与提示），用于非枚举来源的错误码。
     *
     * @param code    业务码
     * @param message 可读提示
     * @param <T>     数据类型
     * @return 错误响应包络
     */
    public static <T> ApiResponse<T> error(int code, String message) {
        return new ApiResponse<>(code, message, null, TraceContext.getOrCreate());
    }

    /** @return 业务码（0 为成功）。 */
    public int getCode() {
        return code;
    }

    public void setCode(int code) {
        this.code = code;
    }

    /** @return 可读提示信息。 */
    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    /** @return 业务数据。 */
    public T getData() {
        return data;
    }

    public void setData(T data) {
        this.data = data;
    }

    /** @return 链路追踪 ID。 */
    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }

    /**
     * @return 是否为成功响应（{@code code == 0}）。
     */
    public boolean isSuccess() {
        return code == SUCCESS_CODE;
    }
}
