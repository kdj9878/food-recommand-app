package com.recommendfood.backend.member.internal.application;

import com.recommendfood.backend.member.internal.records.SsoAccount;

/** 외부 SSO 토큰을 검증하고 서버가 신뢰할 수 있는 계정 정보로 변환한다. */
public interface SsoIdentityVerifier {
    SsoAccount verify(String provider, String idToken);
}
