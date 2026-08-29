package com.recommendfood.backend.member.internal.api;

import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import com.recommendfood.backend.common.ApiForbiddenException;
import com.recommendfood.backend.common.JwtTokenService;
import com.recommendfood.backend.member.internal.application.RequiredConsentService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** 기존 회원의 중요 필수 문서 재동의 전 회원 API 접근을 제한하는 인터셉터 */
class RequiredConsentAccessInterceptor implements HandlerInterceptor {

    static final String REQUIRED_CONSENT_MESSAGE = "중요 약관 재동의가 필요합니다.";

    private static final String MEMBER_API_PREFIX = "/api/me";
    private static final String PROFILE_PATH = "/api/me/profile";
    private static final String REQUIRED_CONSENT_PATH =
            "/api/me/privacy/required-consents";
    private static final String RECOMMENDATIONS_PATH = "/api/foods/recommendations";

    private final JwtTokenService jwtTokenService;
    private final RequiredConsentService requiredConsentService;

    RequiredConsentAccessInterceptor(
            JwtTokenService jwtTokenService,
            RequiredConsentService requiredConsentService
    ) {
        this.jwtTokenService = jwtTokenService;
        this.requiredConsentService = requiredConsentService;
    }

    /**
     * 인증 회원의 재동의 대상을 확인하고 허용된 복구 경로 외의 요청을 차단한다.
     *
     * @param request 현재 HTTP 요청
     * @param response 현재 HTTP 응답
     * @param handler 선택된 요청 핸들러
     * @return 요청 처리를 계속하면 {@code true}
     */
    @Override
    public boolean preHandle(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler
    ) {
        String path = request.getRequestURI();
        String method = request.getMethod();
        if (isRecoveryPath(path, method)) {
            return true;
        }

        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (RECOMMENDATIONS_PATH.equals(path)
                && (authorization == null || authorization.isBlank())) {
            // 게스트의 공통 추천은 회원 재동의와 무관
            return true;
        }

        UUID memberId = jwtTokenService.extractMemberId(authorization);
        if (requiredConsentService.hasPendingRequiredDocuments(memberId)) {
            throw new ApiForbiddenException(REQUIRED_CONSENT_MESSAGE);
        }
        return true;
    }

    private boolean isRecoveryPath(String path, String method) {
        if (path.equals(REQUIRED_CONSENT_PATH)
                || path.startsWith(REQUIRED_CONSENT_PATH + "/")) {
            return true;
        }
        if (PROFILE_PATH.equals(path) && HttpMethod.GET.matches(method)) {
            // Refresh Token 복원 후 재동의 화면을 구성하는 최소 프로필 조회
            return true;
        }
        return MEMBER_API_PREFIX.equals(path) && HttpMethod.DELETE.matches(method);
    }
}
