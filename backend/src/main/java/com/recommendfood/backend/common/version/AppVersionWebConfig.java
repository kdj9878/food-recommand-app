package com.recommendfood.backend.common.version;

import org.springframework.context.annotation.Configuration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** 선택한 API 경로에 최소 지원 버전 검사를 적용한다. */
@Configuration
@EnableConfigurationProperties(AppVersionPolicyProperties.class)
public class AppVersionWebConfig implements WebMvcConfigurer {
    private final AppVersionPolicyProperties properties;

    public AppVersionWebConfig(AppVersionPolicyProperties properties) {
        this.properties = properties;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new AppVersionInterceptor(properties))
                .addPathPatterns(properties.protectedPaths())
                .excludePathPatterns("/api/app/version-policy", "/api/updates");
    }

}
