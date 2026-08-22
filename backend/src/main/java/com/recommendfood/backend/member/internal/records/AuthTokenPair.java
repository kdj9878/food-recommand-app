package com.recommendfood.backend.member.internal.records;

/**
 * 로그인 또는 Refresh Token rotation 결과로 클라이언트에 반환할 토큰 쌍입니다.
 *
 * @param accessToken API 인증에 사용할 JWT Access Token
 * @param refreshToken 세션 복원과 Access Token 재발급에 사용할 Refresh Token 원문
 * @param accessTokenExpiresIn Access Token의 발급 시점 기준 유효 시간(초)
 * @param refreshTokenExpiresIn Refresh Token의 발급 시점 기준 유효 시간(초)
 */
public record AuthTokenPair(String accessToken, String refreshToken, long accessTokenExpiresIn, long refreshTokenExpiresIn) {}
