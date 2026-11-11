package com.recommendfood.backend.common.version;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.HandlerInterceptor;

/** Controller 진입 전에 검사하여 구버전의 인증 갱신과 데이터 변경을 방지하는 인터셉터. */
public class AppVersionInterceptor implements HandlerInterceptor {
    private final AppVersionPolicyProperties properties;

    public AppVersionInterceptor(AppVersionPolicyProperties properties) {
        this.properties = properties;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equals(request.getMethod()) || !properties.enforcementEnabled()) return true;
        AppVersionPolicyProperties.PlatformPolicy policy;
        try {
            policy = properties.policy(request.getHeader("X-App-Platform"));
        } catch (IllegalArgumentException exception) {
            // 헤더 누락으로 이전 앱의 API 차단을 우회하는 상황 방지
            throw new AppUpdateRequiredException();
        }
        if (!policy.enforceApiVersion()) return true;
        try {
            var installed = AppVersion.parse(request.getHeader("X-App-Version"));
            if (installed.compareTo(AppVersion.parse(policy.minimumSupportedVersion())) >= 0) return true;
        } catch (IllegalArgumentException exception) {
            // 형식을 알 수 없는 앱은 최소 버전 호환성을 확인할 수 없는 요청
        }
        throw new AppUpdateRequiredException();
    }
}
