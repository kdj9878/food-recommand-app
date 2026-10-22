package com.recommendfood.backend.member.internal.application;

import com.recommendfood.backend.member.internal.records.SsoAccount;

/** 외부 SSO 토큰을 검증하고 서버가 신뢰할 수 있는 계정 정보로 변환한다. */
public interface SsoIdentityVerifier {

    /**
     * 지정된 제공자가 발급한 ID Token의 서명, 대상 서비스 및 필수 claim을 검증합니다.
     *
     * <p>호출자는 클라이언트가 전달한 계정 식별값을 신뢰하지 않고 이 메서드가 반환한
     * 계정 정보만 회원 조회와 가입에 사용해야 합니다.</p>
     *
     * @param provider ID Token을 발급한 SSO 제공자 코드
     * @param credentials 검증할 provider credential
     * @return 검증된 토큰 claim에서 추출한 계정 정보
     * @throws com.recommendfood.backend.common.ApiAuthenticationException 제공자를 지원하지 않거나 토큰 검증에 실패한 경우
     */
    SsoAccount verify(String provider, SsoCredentials credentials);
}
