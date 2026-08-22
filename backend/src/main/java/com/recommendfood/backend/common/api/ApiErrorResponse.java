package com.recommendfood.backend.common.api;

import java.time.Instant;
import java.util.List;

import org.slf4j.MDC;

/**
 * API 요청 처리 실패 시 클라이언트에 반환하는 공통 오류 응답.
 *
 * @param timestamp 오류 응답 생성 시각.
 * @param status HTTP 상태 코드.
 * @param error HTTP 상태를 설명하는 오류 이름.
 * @param message 클라이언트에 노출할 오류 메시지.
 * @param requestId 서버 로그와 오류 응답을 연결하는 요청 식별자.
 * @param fields 요청 필드별 유효성 검증 오류 목록.
 */
public record ApiErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        String requestId,
        List<FieldErrorResponse> fields
) {

    /**
     * 필드 오류가 없는 공통 API 오류 응답을 생성한다.
     *
     * @param status HTTP 상태 코드.
     * @param error HTTP 상태를 설명하는 오류 이름.
     * @param message 클라이언트에 노출할 오류 메시지.
     * @return 현재 시각과 MDC의 request id가 포함된 API 오류 응답.
     */
    public static ApiErrorResponse of(int status, String error, String message) {
        return new ApiErrorResponse(Instant.now(), status, error, message, currentRequestId(), List.of());
    }

    /**
     * 필드별 유효성 검증 결과가 포함된 API 오류 응답을 생성한다.
     *
     * @param status HTTP 상태 코드.
     * @param error HTTP 상태를 설명하는 오류 이름.
     * @param message 클라이언트에 노출할 오류 메시지.
     * @param fields 요청 필드별 유효성 검증 오류 목록.
     * @return 현재 시각과 MDC의 request id가 포함된 API 오류 응답.
     */
    public static ApiErrorResponse of(
            int status,
            String error,
            String message,
            List<FieldErrorResponse> fields
    ) {
        return new ApiErrorResponse(Instant.now(), status, error, message, currentRequestId(), fields);
    }

    /**
     * 현재 요청의 MDC에 저장된 request id를 반환한다.
     *
     * @return 현재 request id. 요청 컨텍스트가 없으면 {@code null}.
     */
    private static String currentRequestId() {
        return MDC.get("requestId");
    }
}
