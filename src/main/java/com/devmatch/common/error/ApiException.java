package com.devmatch.common.error;

import lombok.Getter;

@Getter
public class ApiException extends RuntimeException {

    private final ErrorCode code;
    private final Object[] args;

    public ApiException(ErrorCode code) {
        this(code, code.defaultMessage(), new Object[0]);
    }

    public ApiException(ErrorCode code, String message) {
        this(code, message, new Object[0]);
    }

    public ApiException(ErrorCode code, String message, Object... args) {
        super(message);
        this.code = code;
        this.args = args == null ? new Object[0] : args;
    }

    public ErrorCode getCode() {
        return code;
    }
}
