package com.recommendfood.backend.member.internal.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import com.recommendfood.backend.common.ApiForbiddenException;
import com.recommendfood.backend.common.JwtTokenService;
import com.recommendfood.backend.member.internal.application.RequiredConsentService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

class RequiredConsentAccessInterceptorTest {

    private static final String AUTHORIZATION = "Bearer access-token";
    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");

    private final JwtTokenService jwtTokenService = mock(JwtTokenService.class);
    private final RequiredConsentService requiredConsentService =
            mock(RequiredConsentService.class);
    private final HttpServletResponse response = mock(HttpServletResponse.class);
    private final RequiredConsentAccessInterceptor interceptor =
            new RequiredConsentAccessInterceptor(
                    jwtTokenService,
                    requiredConsentService
            );

    @BeforeEach
    void setUpAuthentication() {
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);
    }

    @DisplayName("재동의가 남은 회원의 회원 API 요청을 차단한다")
    @Test
    void blocksMemberApiWhileRequiredConsentIsPending() {
        given(requiredConsentService.hasPendingRequiredDocuments(MEMBER_ID))
                .willReturn(true);

        assertThatThrownBy(() -> interceptor.preHandle(
                request("GET", "/api/me/liked-foods", AUTHORIZATION),
                response,
                new Object()
        ))
                .isInstanceOf(ApiForbiddenException.class)
                .hasMessage(RequiredConsentAccessInterceptor.REQUIRED_CONSENT_MESSAGE);
    }

    @DisplayName("재동의를 완료한 회원의 회원 API 요청을 허용한다")
    @Test
    void allowsMemberApiAfterRequiredConsentCompletion() {
        given(requiredConsentService.hasPendingRequiredDocuments(MEMBER_ID))
                .willReturn(false);

        boolean allowed = interceptor.preHandle(
                request("GET", "/api/me/liked-foods", AUTHORIZATION),
                response,
                new Object()
        );

        assertThat(allowed).isTrue();
    }

    @DisplayName("재동의가 남은 인증 회원의 개인화 추천 요청을 차단한다")
    @Test
    void blocksAuthenticatedRecommendationWhileRequiredConsentIsPending() {
        given(requiredConsentService.hasPendingRequiredDocuments(MEMBER_ID))
                .willReturn(true);

        assertThatThrownBy(() -> interceptor.preHandle(
                request("GET", "/api/foods/recommendations", AUTHORIZATION),
                response,
                new Object()
        )).isInstanceOf(ApiForbiddenException.class);
    }

    @DisplayName("인증하지 않은 게스트의 공통 추천은 재동의 확인 없이 허용한다")
    @Test
    void allowsGuestRecommendationWithoutRequiredConsentCheck() {
        boolean allowed = interceptor.preHandle(
                request("GET", "/api/foods/recommendations", null),
                response,
                new Object()
        );

        assertThat(allowed).isTrue();
        verify(jwtTokenService, never()).extractMemberId(null);
        verify(requiredConsentService, never()).hasPendingRequiredDocuments(MEMBER_ID);
    }

    @DisplayName("재동의 화면과 세션 복원에 필요한 경로는 접근 제한에서 제외한다")
    @Test
    void allowsRequiredConsentRecoveryPaths() {
        assertThat(interceptor.preHandle(
                request("GET", "/api/me/privacy/required-consents", AUTHORIZATION),
                response,
                new Object()
        )).isTrue();
        assertThat(interceptor.preHandle(
                request("PUT", "/api/me/privacy/required-consents", AUTHORIZATION),
                response,
                new Object()
        )).isTrue();
        assertThat(interceptor.preHandle(
                request("GET", "/api/me/profile", AUTHORIZATION),
                response,
                new Object()
        )).isTrue();
        assertThat(interceptor.preHandle(
                request("DELETE", "/api/me", AUTHORIZATION),
                response,
                new Object()
        )).isTrue();

        verify(requiredConsentService, never()).hasPendingRequiredDocuments(MEMBER_ID);
    }

    @DisplayName("프로필 변경은 세션 복원 예외에 포함하지 않는다")
    @Test
    void blocksProfileMutationWhileRequiredConsentIsPending() {
        given(requiredConsentService.hasPendingRequiredDocuments(MEMBER_ID))
                .willReturn(true);

        assertThatThrownBy(() -> interceptor.preHandle(
                request("PATCH", "/api/me/profile", AUTHORIZATION),
                response,
                new Object()
        )).isInstanceOf(ApiForbiddenException.class);
    }

    private HttpServletRequest request(String method, String path, String authorization) {
        HttpServletRequest request = mock(HttpServletRequest.class);
        given(request.getMethod()).willReturn(method);
        given(request.getRequestURI()).willReturn(path);
        given(request.getHeader(HttpHeaders.AUTHORIZATION)).willReturn(authorization);
        return request;
    }
}
