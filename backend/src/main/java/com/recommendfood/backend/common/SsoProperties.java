package com.recommendfood.backend.common;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * SSO ID Token 검증에 필요한 제공자별 설정입니다.
 *
 * @param googleClientId Google ID Token의 audience 검증에 사용할 OAuth 클라이언트 ID
 * @param appleClientId Apple ID Token의 audience 검증에 사용할 Bundle ID
 * @param appleTeamId Apple client secret의 issuer에 사용할 Developer Team ID
 * @param appleKeyId Apple client secret 서명 키 ID
 * @param applePrivateKey Apple client secret 서명에 사용할 PKCS#8 PEM private key
 */
@ConfigurationProperties(prefix = "app.sso")
public record SsoProperties(
        String googleClientId,
        String appleClientId,
        String appleTeamId,
        String appleKeyId,
        String applePrivateKey
) {}
