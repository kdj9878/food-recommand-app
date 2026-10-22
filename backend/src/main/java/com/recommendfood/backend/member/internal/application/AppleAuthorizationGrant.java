package com.recommendfood.backend.member.internal.application;

import com.recommendfood.backend.member.internal.records.SsoAccount;

/**
 * Apple authorization code 교환을 통해 확인한 계정과 철회 가능한 credential.
 *
 * @param account 교환 응답의 검증된 Apple 계정
 * @param refreshToken 암호화 저장 전 메모리에서만 취급할 Apple refresh token
 */
public record AppleAuthorizationGrant(SsoAccount account, String refreshToken) {}
