package com.recommendfood.backend.common.api;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import com.recommendfood.backend.common.ApiAuthenticationException;
import com.recommendfood.backend.common.ApiForbiddenException;
import com.recommendfood.backend.common.ExternalServiceUnavailableException;
import com.recommendfood.backend.common.localization.ContentLanguageUnavailableException;
import com.recommendfood.backend.common.version.AppUpdateRequiredException;

/**
 * 애플리케이션 전역에서 발생하는 예외를 처리하기 위한 핸들러 클래스.
 * Spring의 @RestControllerAdvice 어노테이션을 사용하여 컨트롤러 계층에서 발생하는
 * 특정 예외를 감지하고 적절한 응답을 반환한다.
 */
@Slf4j
@RestControllerAdvice
class GlobalExceptionHandler {

    /** JSON 원문과 인증 정보가 예외 로그·응답에 복사되지 않도록 400으로 변환한다. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiErrorResponse> handleUnreadableBody(HttpMessageNotReadableException exception) {
        return errorResponse(HttpStatus.BAD_REQUEST, "Invalid request body.", List.of());
    }

    /** 지원하지 않는 요청 형식은 본문을 노출하지 않고 415로 거부한다. */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<ApiErrorResponse> handleUnsupportedMediaType(HttpMediaTypeNotSupportedException exception) {
        return errorResponse(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Unsupported media type.", List.of());
    }

    /**
     * 필요한 일본어 검수본이 없는 요청을 캐시 불가능한 공통 오류 응답으로 변환한다.
     *
     * @param exception 클라이언트에 전달할 일본어 콘텐츠 미준비 안내를 포함한 예외
     * @return HTTP 503과 {@code Cache-Control: no-store}를 적용한 공통 오류 응답.
     *         응답 메시지는 예외의 메시지를 사용하며 필드 오류 목록은 비어 있다.
     */
    @ExceptionHandler(ContentLanguageUnavailableException.class)
    ResponseEntity<ApiErrorResponse> handleContentLanguageUnavailable(ContentLanguageUnavailableException exception) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .cacheControl(org.springframework.http.CacheControl.noStore())
                .body(ApiErrorResponse.of(503, HttpStatus.SERVICE_UNAVAILABLE.getReasonPhrase(), exception.getMessage(), List.of()));
    }

    /**
     * 최소 지원 버전 검사를 통과하지 못한 요청을 공통 오류 응답으로 변환한다.
     *
     * @param exception 클라이언트에 전달할 앱 업데이트 안내를 포함한 예외
     * @return HTTP 426과 공통 오류 응답. 응답 메시지는 예외의 메시지를 사용하며
     *         필드 오류 목록은 비어 있다.
     */
    @ExceptionHandler(AppUpdateRequiredException.class)
    ResponseEntity<ApiErrorResponse> handleUpdateRequired(AppUpdateRequiredException exception) {
        return errorResponse(HttpStatus.UPGRADE_REQUIRED, exception.getMessage(), List.of());
    }

    /**
     * API 인증 관련 예외를 처리하고 클라이언트에게 적절한 응답을 반환한다.
     *
     * @param exception 처리할 {@code ApiAuthenticationException} 객체.
     *                  인증 실패와 관련된 메시지를 포함한다.
     * @return HTTP 상태 코드 401(UNAUTHORIZED)와 함께 {@code ApiErrorResponse}를 포함한 {@code ResponseEntity} 객체.
     *         응답 메시지는 예외의 메시지를 기반으로 제공되며, 필드 오류 목록은 비어 있다.
     */
    @ExceptionHandler(ApiAuthenticationException.class)
    ResponseEntity<ApiErrorResponse> handleAuthentication(ApiAuthenticationException exception) {
        return errorResponse(HttpStatus.UNAUTHORIZED, exception.getMessage(), List.of());
    }

    /**
     * 인증된 사용자의 현재 상태로 허용되지 않는 API 요청을 처리한다.
     *
     * @param exception 클라이언트에 전달할 접근 거부 사유를 포함한 예외
     * @return HTTP 상태 코드 403과 기존 공통 오류 응답
     */
    @ExceptionHandler(ApiForbiddenException.class)
    ResponseEntity<ApiErrorResponse> handleForbidden(ApiForbiddenException exception) {
        return errorResponse(HttpStatus.FORBIDDEN, exception.getMessage(), List.of());
    }

    /**
     * 인증 제공자 등 외부 서비스의 일시 장애를 재시도 가능한 응답으로 변환한다.
     *
     * @param exception 클라이언트에 전달할 안전한 장애 메시지
     * @return HTTP 상태 코드 503과 기존 공통 오류 응답
     */
    @ExceptionHandler(ExternalServiceUnavailableException.class)
    ResponseEntity<ApiErrorResponse> handleExternalServiceUnavailable(
            ExternalServiceUnavailableException exception
    ) {
        return errorResponse(HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage(), List.of());
    }

    /**
     * MethodArgumentNotValidException이 발생했을 때 유효성 검증 실패 정보를 처리하고 클라이언트에게 적절한 응답을 반환한다.
     *
     * @param exception 클라이언트 요청에서 발생한 MethodArgumentNotValidException 객체.
     *                  포함된 오류 필드와 메시지 정보를 가진다.
     * @return 유효성 검증 실패를 설명하는 ApiErrorResponse를 포함한 ResponseEntity 객체.
     *         HTTP 상태 코드는 400(BAD_REQUEST)이다.
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiErrorResponse> handleMethodArgumentNotValid(MethodArgumentNotValidException exception) {
        List<FieldErrorResponse> fields = exception.getBindingResult().getFieldErrors().stream()
                .map(this::toFieldError)
                .toList();
        return errorResponse(HttpStatus.BAD_REQUEST, "Validation failed.", fields);
    }

    /**
     * HandlerMethodValidationException 예외를 처리하고 클라이언트에게 적절한 응답을 반환한다.
     *
     * @param exception HandlerMethodValidationException 객체.
     *                  핸들러 메서드 유효성 검사 실패와 관련된 정보를 포함한다.
     * @return HTTP 상태 코드 400(BAD_REQUEST)과 함께 ApiErrorResponse를 포함한 ResponseEntity 객체.
     *         응답 메시지에는 예외의 이유(reason)가 포함되며, 필드 오류 목록은 비어 있다.
     */
    @ExceptionHandler(HandlerMethodValidationException.class)
    ResponseEntity<ApiErrorResponse> handleHandlerMethodValidation(HandlerMethodValidationException exception) {
        return errorResponse(HttpStatus.BAD_REQUEST, exception.getReason(), List.of());
    }

    /**
     * ConstraintViolationException 예외를 처리하고 클라이언트에게 적절한 응답을 반환한다.
     *
     * @param exception 클라이언트 요청에서 발생한 ConstraintViolationException 객체.
     *                  유효성 검증 실패와 관련된 메시지를 포함한다.
     * @return HTTP 상태 코드 400(BAD_REQUEST)와 함께 ApiErrorResponse를 포함한 ResponseEntity 객체.
     *         응답 메시지에는 예외의 메시지가 포함되며, 필드 오류 목록은 비어 있다.
     */
    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<ApiErrorResponse> handleConstraintViolation(ConstraintViolationException exception) {
        return errorResponse(HttpStatus.BAD_REQUEST, exception.getMessage(), List.of());
    }

    /**
     * IllegalArgumentException 예외를 처리하고 클라이언트에게 적절한 응답을 반환한다.
     *
     * @param exception 클라이언트 요청 처리 중 발생한 IllegalArgumentException 객체.
     *                  예외에 포함된 메시지를 포함한다.
     * @return HTTP 상태 코드 400(BAD_REQUEST)와 함께 ApiErrorResponse를 포함한 ResponseEntity 객체.
     *         응답 메시지에는 예외의 메시지가 포함되며, 필드 오류 목록은 비어 있다.
     */
    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ApiErrorResponse> handleIllegalArgument(IllegalArgumentException exception) {
        return errorResponse(HttpStatus.BAD_REQUEST, exception.getMessage(), List.of());
    }

    /**
     * 요청 파라미터의 숫자 등 타입 변환 실패를 공통 검증 오류로 변환한다.
     *
     * @param exception 요청 파라미터 타입 변환 오류
     * @return 내부 변환 정보를 노출하지 않는 HTTP 400 응답
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ApiErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException exception) {
        return errorResponse(HttpStatus.BAD_REQUEST, "Invalid request parameter.", List.of());
    }

    /**
     * 존재하지 않는 API 경로나 정적 리소스 요청을 404 응답으로 변환한다.
     *
     * <p>내부 리소스 구조나 예외 메시지를 응답에 노출하지 않는다.</p>
     *
     * @param exception 존재하지 않는 리소스 요청 예외
     * @param request 요청 경로와 메서드를 제공하는 HTTP 요청
     * @return HTTP 상태 코드 404와 표준 오류 응답
     */
    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ApiErrorResponse> handleNoResourceFound(
            NoResourceFoundException exception,
            HttpServletRequest request
    ) {
        log.debug(
                "요청한 리소스를 찾을 수 없습니다. method={}, uri={}, resourcePath={}",
                request.getMethod(),
                request.getRequestURI(),
                exception.getResourcePath()
        );
        return errorResponse(HttpStatus.NOT_FOUND, "Resource not found.", List.of());
    }

    /**
     * 지원하지 않는 HTTP 메서드를 공통 405 응답과 Spring이 제공하는 Allow 헤더로 변환한다.
     *
     * <p>예상 가능한 요청 오류이므로 스택을 기록하지 않고 접근 로그의 WARN 기록만 유지한다.</p>
     *
     * @param exception 요청 메서드와 지원 메서드를 포함한 예외
     * @return 내부 예외 메시지를 노출하지 않는 HTTP 405 응답
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ApiErrorResponse> handleMethodNotSupported(HttpRequestMethodNotSupportedException exception) {
        var response = errorResponse(HttpStatus.METHOD_NOT_ALLOWED, "Method not allowed.", List.of());
        return new ResponseEntity<>(response.getBody(), exception.getHeaders(), response.getStatusCode());
    }

    /**
     * 처리되지 않은 예외(Exception)를 처리하고 클라이언트에게 HTTP 상태 코드 500(INTERNAL_SERVER_ERROR)와 함께
     * 적절한 응답을 반환한다.
     *
     * @param exception 처리되지 않은 예외 객체. 예외 발생 시 포함된 메시지와 스택 트레이스를 가진다.
     * @param request 예외가 발생한 요청 정보를 포함한 {@link HttpServletRequest} 객체. URI와 HTTP 메서드 등을 포함한다.
     * @return HTTP 상태 코드 500(INTERNAL_SERVER_ERROR)와 함께 ApiErrorResponse 객체를 포함한 ResponseEntity.
     *         반환 메시지는 일반적인 내부 서버 오류 메시지를 제공하며, 필드 오류 목록은 비어 있다.
     */
    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiErrorResponse> handleUnhandledException(Exception exception, HttpServletRequest request) {
        log.error("요청 처리 중 예상하지 못한 예외가 발생했습니다. method={}, uri={}",
                request.getMethod(),
                request.getRequestURI(),
                exception
        );

        return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error.", List.of());
    }

    /** 상태 코드와 오류 내용을 기존 공통 응답 형식으로 조립한다. */
    private ResponseEntity<ApiErrorResponse> errorResponse(
            HttpStatus status, String message, List<FieldErrorResponse> fields
    ) {
        return ResponseEntity.status(status)
                .body(ApiErrorResponse.of(status.value(), status.getReasonPhrase(), message, fields));
    }

    /**
     * 주어진 {@link FieldError} 객체를 기반으로 필드 오류 응답 객체를 생성한다.
     *
     * @param fieldError {@link FieldError} 객체. 필드 이름과 기본 오류 메시지를 포함한다.
     * @return 변환된 {@link FieldErrorResponse} 객체. 필드 이름과 오류 메시지를 포함한다.
     */
    private FieldErrorResponse toFieldError(FieldError fieldError) {
        return new FieldErrorResponse(fieldError.getField(), fieldError.getDefaultMessage());
    }
}
