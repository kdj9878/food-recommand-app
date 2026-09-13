package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.recommendfood.backend.common.ApiAuthenticationException;
import com.recommendfood.backend.common.SsoProperties;

class GoogleSsoIdentityVerifierTest {

    @DisplayName("Spring 컨텍스트는 운영 설정 생성자를 선택한다")
    @Test
    void createsVerifierFromSpringContext() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean(SsoProperties.class, () -> new SsoProperties(
                    "client-id", "apple-client-id", "", "", ""
            ));
            context.register(GoogleSsoIdentityVerifier.class);

            context.refresh();

            assertThat(context.getBean(GoogleSsoIdentityVerifier.class)).isNotNull();
        }
    }

    @DisplayName("검증된 ID Token은 이메일 없이 subject만 계정 정보로 사용한다")
    @Test
    void verifiesSubjectWithoutReadingEmail() throws Exception {
        GoogleIdTokenVerifier tokenVerifier = mock(GoogleIdTokenVerifier.class);
        GoogleIdToken token = mock(GoogleIdToken.class);
        GoogleIdToken.Payload payload = new GoogleIdToken.Payload();
        payload.setSubject("google-subject");
        payload.setEmail(null);
        when(tokenVerifier.verify("id-token")).thenReturn(token);
        when(token.getPayload()).thenReturn(payload);

        var verifier = new GoogleSsoIdentityVerifier(tokenVerifier);
        var account = verifier.verify(new SsoCredentials("id-token", null, null));

        assertThat(verifier.provider()).isEqualTo("google");
        assertThat(account.externalId()).isEqualTo("google-subject");
    }

    @DisplayName("Google 검증기가 null 토큰을 반환하면 인증을 거부한다")
    @Test
    void rejectsInvalidToken() throws Exception {
        GoogleIdTokenVerifier tokenVerifier = mock(GoogleIdTokenVerifier.class);
        when(tokenVerifier.verify("invalid-token")).thenReturn(null);

        assertThatThrownBy(() -> new GoogleSsoIdentityVerifier(tokenVerifier)
                .verify(new SsoCredentials("invalid-token", null, null)))
                .isInstanceOf(ApiAuthenticationException.class)
                .hasMessage("SSO ID Token이 올바르지 않습니다.");
    }

    @DisplayName("검증된 ID Token에 subject가 없으면 인증을 거부한다")
    @Test
    void rejectsTokenWithoutSubject() throws Exception {
        GoogleIdTokenVerifier tokenVerifier = mock(GoogleIdTokenVerifier.class);
        GoogleIdToken token = mock(GoogleIdToken.class);
        when(tokenVerifier.verify("id-token")).thenReturn(token);
        when(token.getPayload()).thenReturn(new GoogleIdToken.Payload());

        assertThatThrownBy(() -> new GoogleSsoIdentityVerifier(tokenVerifier)
                .verify(new SsoCredentials("id-token", null, null)))
                .isInstanceOf(ApiAuthenticationException.class)
                .hasMessage("SSO ID Token이 올바르지 않습니다.");
    }
}
