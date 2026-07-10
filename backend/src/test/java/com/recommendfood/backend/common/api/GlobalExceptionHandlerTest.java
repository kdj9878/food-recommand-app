package com.recommendfood.backend.common.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler exceptionHandler = new GlobalExceptionHandler();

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
}
