package io.github.ricewines.auth.exception;

import lombok.Getter;

/// 认证业务异常
@Getter
public class AuthException extends RuntimeException {

    /// 业务错误码
    private final int code;

    public AuthException(String message) {
        super(message);
        this.code = 0;
    }

    public AuthException(int code, String message) {
        super(message);
        this.code = code;
    }

    public AuthException(String message, Throwable cause) {
        super(message, cause);
        this.code = 0;
    }
}
