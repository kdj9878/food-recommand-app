package com.recommendfood.backend.member.internal.application;

import com.recommendfood.backend.member.internal.records.SsoAccount;

/** 제공자 하나의 SSO ID Token 검증 계약. */
interface SsoProviderIdentityVerifier {

    /**
     * 이 구현이 처리하는 provider 코드를 반환한다.
     *
     * @return 소문자 provider 코드
     */
    String provider();

    /**
     * 제공자 credential을 검증해 신뢰할 수 있는 계정 식별자로 변환한다.
     *
     * @param credentials 클라이언트가 전달한 제공자 credential
     * @return 검증된 외부 계정
     */
    SsoAccount verify(SsoCredentials credentials);
}
