package com.recommendfood.backend.common;

/** 인증은 유효하지만 현재 상태에서 API 사용이 허용되지 않을 때 발생하는 예외 */
public class ApiForbiddenException extends RuntimeException {

    /**
     * 클라이언트에 전달할 접근 거부 사유로 예외를 생성한다.
     *
     * @param message 사용자에게 노출 가능한 접근 거부 사유
     */
    public ApiForbiddenException(String message) {
        super(message);
    }
}
