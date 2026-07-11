package com.recommendfood.backend.member.internal.records;

public record AuthTokenPair(String accessToken, String refreshToken, long accessTokenExpiresIn, long refreshTokenExpiresIn) {}
