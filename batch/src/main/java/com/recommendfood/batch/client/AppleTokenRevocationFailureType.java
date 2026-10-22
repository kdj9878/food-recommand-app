package com.recommendfood.batch.client;

/** 민감정보 없이 구분하는 Apple token 철회 실패 유형. */
public enum AppleTokenRevocationFailureType {
    /** 저장된 credential 암호문 복호화 실패. */
    CREDENTIAL_DECRYPTION("credential_decryption"),
    /** Apple client secret 생성 실패. */
    CLIENT_SECRET_GENERATION("client_secret_generation"),
    /** Apple 철회 API 연결 실패. */
    APPLE_API_CONNECTION("apple_api_connection"),
    /** Apple 철회 API 오류 응답. */
    APPLE_API_RESPONSE("apple_api_response");

    private final String logValue;

    AppleTokenRevocationFailureType(String logValue) {
        this.logValue = logValue;
    }

    /** 운영 로그에 기록할 안정적인 식별자. */
    public String logValue() {
        return logValue;
    }
}
