package com.recommendfood.backend.member.internal.application;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.recommendfood.backend.common.ApiAuthenticationException;
import com.recommendfood.backend.member.internal.records.SsoAccount;

/** 외부 SSO 토큰을 검증하고 서버가 신뢰할 수 있는 계정 정보로 변환한다. */
@Component
public class SsoIdentityVerifier {

    private final Map<String, SsoProviderIdentityVerifier> verifiers;

    /**
     * 제공자별 검증기를 등록한다. 동일 provider 코드가 중복되면 기동을 거부한다.
     *
     * @param verifiers 제공자별 ID Token 검증기
     */
    SsoIdentityVerifier(List<SsoProviderIdentityVerifier> verifiers) {
        this.verifiers = verifiers.stream().collect(Collectors.toUnmodifiableMap(
                SsoProviderIdentityVerifier::provider, Function.identity()));
    }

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
    public SsoAccount verify(String provider, SsoCredentials credentials) {
        SsoProviderIdentityVerifier verifier = verifiers.get(provider);
        if (verifier == null) {
            throw new ApiAuthenticationException("지원하지 않는 SSO 제공자입니다.");
        }
        return verifier.verify(credentials);
    }
}
