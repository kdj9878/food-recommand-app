package com.recommendfood.backend.common;

/** API 인증 토큰이 없거나 유효하지 않을 때 발생하는 예외입니다. */
public class ApiAuthenticationException extends IllegalArgumentException {

    /**
     * 클라이언트에 전달할 인증 실패 사유로 예외를 생성합니다.
     *
     * @param message 민감한 토큰 값이나 내부 검증 정보를 포함하지 않는 인증 실패 메시지
     */
    public ApiAuthenticationException(String message) {
        super(message);
    }
}
