package com.recommendfood.backend.common;

/** 외부 서비스의 일시 장애로 현재 요청을 완료할 수 없을 때 사용하는 예외. */
public class ExternalServiceUnavailableException extends RuntimeException {

    /**
     * 클라이언트에 노출할 안전한 메시지로 예외를 생성한다.
     *
     * @param message 외부 서비스나 credential을 노출하지 않는 사용자 메시지
     */
    public ExternalServiceUnavailableException(String message) {
        super(message);
    }
}
