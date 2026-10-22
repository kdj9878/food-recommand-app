package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import com.recommendfood.backend.common.ExternalServiceUnavailableException;

import com.recommendfood.backend.common.ApiAuthenticationException;
import com.recommendfood.backend.member.internal.records.SsoAccount;

@ExtendWith(MockitoExtension.class)
@ExtendWith(OutputCaptureExtension.class)
class AppleAuthorizationCodeExchangerTest {
    @Mock AppleTokenClient tokenClient;
    @Mock AppleSsoIdentityVerifier identityVerifier;
    @InjectMocks AppleAuthorizationCodeExchanger exchanger;

    @DisplayName("교환된 ID Token의 계정이 최초 ID Token과 같으면 refresh token을 반환한다")
    @Test
    void exchangesAndMatchesAccount() {
        SsoCredentials credentials = new SsoCredentials("initial-id-token", "code", "raw-nonce");
        SsoAccount account = new SsoAccount("apple-subject");
        given(tokenClient.exchange("code"))
                .willReturn(new AppleTokenClient.AppleTokenResponse("exchanged-id-token", "refresh-token"));
        given(identityVerifier.verify(new SsoCredentials("exchanged-id-token", null, "raw-nonce")))
                .willReturn(account);

        AppleAuthorizationGrant result = exchanger.exchange(credentials, account);

        assertThat(result.account()).isEqualTo(account);
        assertThat(result.refreshToken()).isEqualTo("refresh-token");
        verify(identityVerifier).verify(new SsoCredentials("exchanged-id-token", null, "raw-nonce"));
    }

    @DisplayName("교환된 ID Token의 계정이 최초 ID Token과 다르면 인증을 거부한다")
    @Test
    void rejectsDifferentAccount() {
        SsoCredentials credentials = new SsoCredentials("initial-id-token", "code", "raw-nonce");
        given(tokenClient.exchange("code"))
                .willReturn(new AppleTokenClient.AppleTokenResponse("exchanged-id-token", "refresh-token"));
        given(identityVerifier.verify(new SsoCredentials("exchanged-id-token", null, "raw-nonce")))
                .willReturn(new SsoAccount("different-subject"));

        assertThatThrownBy(() -> exchanger.exchange(credentials, new SsoAccount("apple-subject")))
                .isInstanceOf(ApiAuthenticationException.class)
                .hasMessage("Apple 인증 정보가 만료되었습니다. 다시 로그인해 주세요.");
    }

    @Test
    void identifiesExchangedTokenValidationFailure(CapturedOutput output) {
        given(tokenClient.exchange("code"))
                .willReturn(new AppleTokenClient.AppleTokenResponse("exchanged-id-token", "refresh-token"));
        var rejection = new ApiAuthenticationException("SSO ID Token이 올바르지 않습니다.");
        given(identityVerifier.verify(new SsoCredentials("exchanged-id-token", null, "raw-nonce")))
                .willThrow(rejection);

        assertThatThrownBy(() -> exchanger.exchange(
                new SsoCredentials("initial-id-token", "code", "raw-nonce"), new SsoAccount("apple-subject")))
                .isSameAs(rejection);
        assertThat(output.getOut()).contains("stage=exchanged_id_token_validation")
                .doesNotContain("initial-id-token", "exchanged-id-token", "refresh-token", "raw-nonce", "apple-subject");
    }

    @Test
    void identifiesExchangedTokenKeyLookupFailure(CapturedOutput output) {
        given(tokenClient.exchange("code"))
                .willReturn(new AppleTokenClient.AppleTokenResponse("exchanged-id-token", "refresh-token"));
        var rejection = new ExternalServiceUnavailableException("Apple 로그인 서비스에 연결할 수 없습니다.");
        given(identityVerifier.verify(new SsoCredentials("exchanged-id-token", null, "raw-nonce")))
                .willThrow(rejection);

        assertThatThrownBy(() -> exchanger.exchange(
                new SsoCredentials("initial-id-token", "code", "raw-nonce"), new SsoAccount("apple-subject")))
                .isSameAs(rejection);
        assertThat(output.getOut()).contains("stage=exchanged_id_token_validation");
    }
}
