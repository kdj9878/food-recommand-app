package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.recommendfood.backend.common.ApiAuthenticationException;
import com.recommendfood.backend.member.internal.records.SsoAccount;

class SsoIdentityVerifierTest {

    @DisplayName("provider 코드에 해당하는 검증기로 요청을 위임한다")
    @ParameterizedTest
    @ValueSource(strings = {"google", "apple"})
    void delegatesToProviderVerifier(String provider) {
        SsoProviderIdentityVerifier google = mock(SsoProviderIdentityVerifier.class);
        SsoProviderIdentityVerifier apple = mock(SsoProviderIdentityVerifier.class);
        SsoCredentials credentials = new SsoCredentials("id-token", null, null);
        SsoAccount account = new SsoAccount("subject");
        given(google.provider()).willReturn("google");
        given(apple.provider()).willReturn("apple");
        var selected = "google".equals(provider) ? google : apple;
        var other = "google".equals(provider) ? apple : google;
        given(selected.verify(credentials)).willReturn(account);

        var verifier = new SsoIdentityVerifier(List.of(google, apple));

        assertThat(verifier.verify(provider, credentials)).isSameAs(account);
        verify(selected).verify(credentials);
        verify(other, never()).verify(credentials);
    }

    @DisplayName("등록되지 않은 provider는 인증을 거부한다")
    @Test
    void rejectsUnsupportedProvider() {
        var verifier = new SsoIdentityVerifier(List.of());

        assertThatThrownBy(() -> verifier.verify(
                "unknown",
                new SsoCredentials("id-token", null, null)
        ))
                .isInstanceOf(ApiAuthenticationException.class)
                .hasMessage("지원하지 않는 SSO 제공자입니다.");
    }

    @DisplayName("같은 provider 코드가 중복되면 검증기 구성을 거부한다")
    @Test
    void rejectsDuplicateProviders() {
        var google = mock(SsoProviderIdentityVerifier.class);
        given(google.provider()).willReturn("google");

        assertThatThrownBy(() -> new SsoIdentityVerifier(List.of(google, google)))
                .isInstanceOf(IllegalStateException.class);
    }

    @DisplayName("제공자 검증 실패를 원래 인증 예외로 전달한다")
    @Test
    void propagatesProviderFailure() {
        var google = mock(SsoProviderIdentityVerifier.class);
        var credentials = new SsoCredentials("invalid-token", null, null);
        var failure = new ApiAuthenticationException("SSO ID Token이 올바르지 않습니다.");
        given(google.provider()).willReturn("google");
        given(google.verify(credentials)).willThrow(failure);
        var verifier = new SsoIdentityVerifier(List.of(google));

        assertThatThrownBy(() -> verifier.verify("google", credentials)).isSameAs(failure);
    }
}
