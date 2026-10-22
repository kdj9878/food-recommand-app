package com.recommendfood.batch.client;

/** Apple token 철회 요청을 완료하지 못했을 때 재시도를 지시하는 예외. */
public class AppleTokenRevocationException extends RuntimeException {
    private final AppleTokenRevocationFailureType failureType;

    /**
     * 민감정보를 포함하지 않은 실패 유형과 메시지로 예외를 생성한다.
     *
     * @param failureType 운영 로그에 기록할 실패 유형
     * @param message 민감정보를 포함하지 않은 오류 메시지
     * @param cause 원인이 된 설정 또는 HTTP 클라이언트 예외
     */
    public AppleTokenRevocationException(
            AppleTokenRevocationFailureType failureType,
            String message,
            Throwable cause
    ) {
        super(message, cause);
        this.failureType = failureType;
    }

    /**
     * 운영 로그와 재시도 판단에 사용할 실패 유형.
     *
     * @return credential이나 token을 포함하지 않은 실패 유형
     */
    public AppleTokenRevocationFailureType failureType() {
        return failureType;
    }
}
