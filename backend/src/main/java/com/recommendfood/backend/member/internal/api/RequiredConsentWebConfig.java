package com.recommendfood.backend.member.internal.api;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.recommendfood.backend.common.JwtTokenService;
import com.recommendfood.backend.member.internal.application.RequiredConsentService;

/** 중요 필수 문서 재동의 접근 제한을 회원·개인화 API에 적용하는 MVC 설정 */
@Configuration
class RequiredConsentWebConfig implements WebMvcConfigurer {

    private final ObjectProvider<JwtTokenService> jwtTokenServiceProvider;
    private final ObjectProvider<RequiredConsentService> requiredConsentServiceProvider;

    RequiredConsentWebConfig(
            ObjectProvider<JwtTokenService> jwtTokenServiceProvider,
            ObjectProvider<RequiredConsentService> requiredConsentServiceProvider
    ) {
        this.jwtTokenServiceProvider = jwtTokenServiceProvider;
        this.requiredConsentServiceProvider = requiredConsentServiceProvider;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        JwtTokenService jwtTokenService = jwtTokenServiceProvider.getIfAvailable();
        RequiredConsentService requiredConsentService =
                requiredConsentServiceProvider.getIfAvailable();
        if (jwtTokenService == null || requiredConsentService == null) {
            // 컨트롤러 단위 MVC 테스트처럼 전체 인증 구성이 없는 애플리케이션 컨텍스트
            return;
        }

        registry.addInterceptor(new RequiredConsentAccessInterceptor(
                        jwtTokenService,
                        requiredConsentService
                ))
                .addPathPatterns(
                        "/api/me",
                        "/api/me/**",
                        "/api/foods/recommendations"
                );
    }
}
