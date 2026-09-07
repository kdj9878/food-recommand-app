package com.recommendfood.backend.member.internal.application;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.recommendfood.backend.common.ApiAuthenticationException;
import com.recommendfood.backend.member.internal.records.SsoAccount;

/** provider 코드에 맞는 SSO 검증 구현을 선택한다. */
@Component
class DelegatingSsoIdentityVerifier implements SsoIdentityVerifier {
    private final Map<String, SsoProviderIdentityVerifier> verifiers;

    DelegatingSsoIdentityVerifier(List<SsoProviderIdentityVerifier> verifiers) {
        this.verifiers = verifiers.stream().collect(Collectors.toUnmodifiableMap(
                SsoProviderIdentityVerifier::provider,
                Function.identity()
        ));
    }

    @Override
    public SsoAccount verify(String provider, SsoCredentials credentials) {
        SsoProviderIdentityVerifier verifier = verifiers.get(provider);
        if (verifier == null) {
            throw new ApiAuthenticationException("지원하지 않는 SSO 제공자입니다.");
        }
        return verifier.verify(credentials);
    }
}
