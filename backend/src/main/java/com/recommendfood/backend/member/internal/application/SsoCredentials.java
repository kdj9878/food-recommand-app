package com.recommendfood.backend.member.internal.application;

/**
 * SSO 제공자 인증 응답 중 서버 검증에 필요한 값.
 *
 * @param idToken 제공자가 발급한 ID Token
 * @param authorizationCode Apple이 발급한 일회용 authorization code
 * @param rawNonce Apple 인증 요청에 사용한 nonce의 해시 전 원문
 */
public record SsoCredentials(
        String idToken,
        String authorizationCode,
        String rawNonce
) {
}
