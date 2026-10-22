package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.recommendfood.backend.common.ApiAuthenticationException;
import com.recommendfood.backend.member.internal.records.SsoAccount;

class DelegatingSsoIdentityVerifierTest {

    @DisplayName("provider 코드에 해당하는 검증기로 요청을 위임한다")
    @Test
    void delegatesToProviderVerifier() {
        SsoProviderIdentityVerifier google = mock(SsoProviderIdentityVerifier.class);
        SsoCredentials credentials = new SsoCredentials("id-token", null, null);
        SsoAccount account = new SsoAccount("subject");
        given(google.provider()).willReturn("google");
        given(google.verify(credentials)).willReturn(account);

        var verifier = new DelegatingSsoIdentityVerifier(List.of(google));

        assertThat(verifier.verify("google", credentials)).isSameAs(account);
    }

    @DisplayName("등록되지 않은 provider는 인증을 거부한다")
    @Test
    void rejectsUnsupportedProvider() {
        var verifier = new DelegatingSsoIdentityVerifier(List.of());

        assertThatThrownBy(() -> verifier.verify(
                "unknown",
                new SsoCredentials("id-token", null, null)
        ))
                .isInstanceOf(ApiAuthenticationException.class)
                .hasMessage("지원하지 않는 SSO 제공자입니다.");
    }
}
