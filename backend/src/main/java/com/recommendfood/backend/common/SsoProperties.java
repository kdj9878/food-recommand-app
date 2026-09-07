package com.recommendfood.backend.common;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * SSO ID Token 검증에 필요한 제공자별 설정입니다.
 *
 * @param googleClientId Google ID Token의 audience 검증에 사용할 OAuth 클라이언트 ID
 * @param appleClientId Apple ID Token의 audience 검증에 사용할 Bundle ID
 */
@ConfigurationProperties(prefix = "app.sso")
public record SsoProperties(String googleClientId, String appleClientId) {}
