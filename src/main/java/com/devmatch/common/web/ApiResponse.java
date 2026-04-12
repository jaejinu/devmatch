package com.devmatch.common.web;

import com.devmatch.common.error.ErrorCode;

public record ApiResponse<T>(boolean success, T data, ApiError error) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, data, null);
    }

    public static <T> ApiResponse<T> ok() {
        return new ApiResponse<>(true, null, null);
    }

    public static <T> ApiResponse<T> error(ErrorCode code) {
        return error(code, code.defaultMessage());
    }

    public static <T> ApiResponse<T> error(ErrorCode code, String messageOverride) {
        String message = messageOverride != null ? messageOverride : code.defaultMessage();
        return new ApiResponse<>(false, null, new ApiError(code.name(), message, code.status().value()));
    }
}
