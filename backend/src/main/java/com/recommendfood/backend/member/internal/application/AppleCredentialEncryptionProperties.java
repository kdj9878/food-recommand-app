package com.recommendfood.backend.member.internal.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Apple refresh token 암호화에 사용할 키 링 설정.
 *
 * @param activeKeyVersion 새 암호문에 기록할 활성 키 버전
 * @param keys 쉼표로 구분한 {@code version=base64Key} 형식의 AES-256 키 목록
 */
@ConfigurationProperties(prefix = "app.sso.apple-credential-encryption")
public record AppleCredentialEncryptionProperties(
        String activeKeyVersion,
        String keys
) {}
