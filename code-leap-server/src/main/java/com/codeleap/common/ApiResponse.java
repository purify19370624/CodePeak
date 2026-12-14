package com.codeleap.common;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * 统一响应体：code 为 0 表示成功，其余为 HTTP 状态码。
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record ApiResponse<T>(int code, String message, T data) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(0, "ok", data);
    }

    public static <T> ApiResponse<T> fail(int code, String message) {
        return new ApiResponse<>(code, message, null);
    }
}
