package com.recommendfood.backend.common.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpMethod;
import org.springframework.core.MethodParameter;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import com.recommendfood.backend.common.ApiAuthenticationException;
import com.recommendfood.backend.common.ApiForbiddenException;
import com.recommendfood.backend.common.ExternalServiceUnavailableException;
import com.recommendfood.backend.common.version.AppUpdateRequiredException;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler exceptionHandler = new GlobalExceptionHandler();

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @DisplayName("인증 예외를 401 응답으로 변환한다")
    @Test
    void handleAuthenticationReturnsUnauthorized() {
        MDC.put("requestId", "request-123");
        ResponseEntity<ApiErrorResponse> response = exceptionHandler.handleAuthentication(
                new ApiAuthenticationException("인증 토큰이 만료되었습니다.")
        );

        assertThat(response.getStatusCode().value()).isEqualTo(401);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().message()).isEqualTo("인증 토큰이 만료되었습니다.");
        assertThat(response.getBody().requestId()).isEqualTo("request-123");
        assertThat(response.getBody().fields()).isEmpty();
    }

    @DisplayName("접근 제한 예외를 403 응답으로 변환한다")
    @Test
    void handleForbiddenReturnsForbidden() {
        ResponseEntity<ApiErrorResponse> response = exceptionHandler.handleForbidden(
                new ApiForbiddenException("중요 약관 재동의가 필요합니다.")
        );

        assertThat(response.getStatusCode().value()).isEqualTo(403);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().message()).isEqualTo("중요 약관 재동의가 필요합니다.");
        assertThat(response.getBody().fields()).isEmpty();
    }

    @DisplayName("외부 서비스 장애 예외를 503 응답으로 변환한다")
    @Test
    void handleExternalServiceUnavailableReturnsServiceUnavailable() {
        ResponseEntity<ApiErrorResponse> response = exceptionHandler.handleExternalServiceUnavailable(
                new ExternalServiceUnavailableException("Apple 로그인 서비스에 연결할 수 없습니다.")
        );

        assertThat(response.getStatusCode().value()).isEqualTo(503);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().message()).isEqualTo("Apple 로그인 서비스에 연결할 수 없습니다.");
        assertThat(response.getBody().fields()).isEmpty();
    }

    @DisplayName("핸들러 메서드 validation 예외를 400 응답으로 변환한다")
    @Test
    void handleHandlerMethodValidationReturnsBadRequest() {
        HandlerMethodValidationException exception = mock(HandlerMethodValidationException.class);
        given(exception.getReason()).willReturn("Validation failed.");

        ResponseEntity<ApiErrorResponse> response = exceptionHandler.handleHandlerMethodValidation(exception);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().message()).isEqualTo("Validation failed.");
        assertThat(response.getBody().fields()).isEmpty();
    }

    @DisplayName("존재하지 않는 리소스 예외를 내부 정보 없는 404 응답으로 변환한다")
    @Test
    void handleNoResourceFoundReturnsNotFound() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        given(request.getMethod()).willReturn("GET");
        given(request.getRequestURI()).willReturn("/resources/definitely-not-present");
        NoResourceFoundException exception = new NoResourceFoundException(
                HttpMethod.GET,
                "resources/definitely-not-present"
        );

        ResponseEntity<ApiErrorResponse> response =
                exceptionHandler.handleNoResourceFound(exception, request);

        assertThat(response.getStatusCode().value()).isEqualTo(404);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().message()).isEqualTo("Resource not found.");
        assertThat(response.getBody().message())
                .doesNotContain("resources/definitely-not-present");
        assertThat(response.getBody().fields()).isEmpty();
    }

    @DisplayName("여러 지원 메서드를 Allow 헤더에 유지한다")
    @Test
    void methodNotSupportedPreservesAllowedMethods() {
        var response = exceptionHandler.handleMethodNotSupported(
                new HttpRequestMethodNotSupportedException("DELETE", java.util.List.of("GET", "POST")));

        assertThat(response.getStatusCode().value()).isEqualTo(405);
        assertThat(response.getHeaders().getAllow()).containsExactlyInAnyOrder(HttpMethod.GET, HttpMethod.POST);
    }

    @DisplayName("지원 메서드 정보가 없어도 405 공통 응답을 반환한다")
    @Test
    void methodNotSupportedWithoutAllowedMethods() {
        var response = exceptionHandler.handleMethodNotSupported(
                new HttpRequestMethodNotSupportedException("GET"));

        assertThat(response.getStatusCode().value()).isEqualTo(405);
        assertThat(response.getHeaders().getAllow()).isEmpty();
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().message()).isEqualTo("Method not allowed.");
    }

    @DisplayName("처리되지 않은 예외를 500 응답으로 변환한다")
    @Test
    void handleUnhandledExceptionReturnsInternalServerError() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        given(request.getMethod()).willReturn("GET");
        given(request.getRequestURI()).willReturn("/api/test");

        ResponseEntity<ApiErrorResponse> response = exceptionHandler.handleUnhandledException(
                new RuntimeException("database password leaked"),
                request
        );

        assertThat(response.getStatusCode().value()).isEqualTo(500);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().message()).isEqualTo("Internal server error.");
        assertThat(response.getBody().message()).doesNotContain("database password leaked");
        assertThat(response.getBody().fields()).isEmpty();
    }

    @DisplayName("오류 종류별 HTTP 상태와 공통 응답 필드 및 요청 식별자를 유지한다")
    @ParameterizedTest
    @CsvSource({
            "400, Bad Request", "401, Unauthorized", "403, Forbidden", "404, Not Found",
            "405, Method Not Allowed", "426, Upgrade Required", "500, Internal Server Error", "503, Service Unavailable"
    })
    void preservesCommonErrorEnvelope(int status, String reason) {
        MDC.put("requestId", "error-contract-request");
        var request = mock(HttpServletRequest.class);
        var response = switch (status) {
            case 400 -> exceptionHandler.handleIllegalArgument(new IllegalArgumentException("Invalid input."));
            case 401 -> exceptionHandler.handleAuthentication(new ApiAuthenticationException("Unauthorized."));
            case 403 -> exceptionHandler.handleForbidden(new ApiForbiddenException("Forbidden."));
            case 404 -> exceptionHandler.handleNoResourceFound(
                    new NoResourceFoundException(HttpMethod.GET, "missing-resource"), request);
            case 405 -> exceptionHandler.handleMethodNotSupported(new HttpRequestMethodNotSupportedException("GET"));
            case 426 -> exceptionHandler.handleUpdateRequired(new AppUpdateRequiredException());
            case 500 -> exceptionHandler.handleUnhandledException(new RuntimeException("Internal detail."), request);
            case 503 -> exceptionHandler.handleExternalServiceUnavailable(
                    new ExternalServiceUnavailableException("Unavailable."));
            default -> throw new AssertionError("테스트에서 지원하지 않는 상태 코드");
        };

        assertThat(response.getStatusCode().value()).isEqualTo(status);
        var body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.status()).isEqualTo(status);
        assertThat(body.error()).isEqualTo(reason);
        assertThat(body.requestId()).isEqualTo("error-contract-request");
        assertThat(body.timestamp()).isNotNull();
        assertThat(body.fields()).isEmpty();
    }

    @DisplayName("응답 조립을 공유해도 필드별 validation 오류 목록을 유지한다")
    @Test
    void preservesValidationFieldErrors() {
        var binding = new BeanPropertyBindingResult(new Object(), "request");
        binding.addError(new FieldError("request", "name", "이름은 필수입니다."));
        var exception = new MethodArgumentNotValidException(mock(MethodParameter.class), binding);

        var response = exceptionHandler.handleMethodArgumentNotValid(exception);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().message()).isEqualTo("Validation failed.");
        assertThat(response.getBody().fields())
                .containsExactly(new FieldErrorResponse("name", "이름은 필수입니다."));
    }
}
