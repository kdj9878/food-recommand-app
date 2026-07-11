package com.recommendfood.backend.common;

/** API 인증 토큰이 없거나 유효하지 않을 때 발생하는 예외입니다. */
public class ApiAuthenticationException extends IllegalArgumentException {
    public ApiAuthenticationException(String message) {
        super(message);
    }
}
