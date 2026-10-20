package com.recommendfood.batch.client;

/** Apple token 철회 요청을 완료하지 못했을 때 재시도를 지시하는 예외. */
public class AppleTokenRevocationException extends RuntimeException {
    /** 민감정보를 포함하지 않은 메시지로 예외를 생성한다. */
    public AppleTokenRevocationException(String message) {
        super(message);
    }
}
