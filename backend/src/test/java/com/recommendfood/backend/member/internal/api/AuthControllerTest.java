package com.recommendfood.backend.member.internal.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.recommendfood.backend.common.ApiAuthenticationException;
import com.recommendfood.backend.member.internal.application.AuthSessionService;
import com.recommendfood.backend.member.internal.application.RefreshTokenService;
import com.recommendfood.backend.member.internal.application.SsoIdentityVerifier;
import com.recommendfood.backend.member.internal.records.AuthTokenPair;
import com.recommendfood.backend.member.internal.records.AuthSessionResult;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.records.MemberProfileCommand;
import com.recommendfood.backend.member.internal.records.SsoAccount;

@WebMvcTest(AuthController.class)
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthSessionService authSessionService;

    @MockitoBean
    private RefreshTokenService refreshTokenService;

    @MockitoBean
    private SsoIdentityVerifier ssoIdentityVerifier;

    @BeforeEach
    void setUpIdentityVerifier() {
        given(ssoIdentityVerifier.verify(eq("google"), any()))
                .willReturn(new SsoAccount("verified-subject", "verified@example.com", "Verified User"));
    }

    @DisplayName("기존 SSO 회원 로그인은 프로필과 액세스 토큰을 반환한다")
    @Test
    void loginReturnsRegisteredProfileWithAccessToken() throws Exception {
        MemberProfile profile = MemberProfile.create(
                "google",
                "external-1",
                "user@example.com",
                "Google User",
                "민지",
                "F",
                1995
        );
        given(authSessionService.login(eq("google"), eq("verified-subject"), any()))
                .willReturn(Optional.of(new AuthSessionResult(
                        profile,
                        new AuthTokenPair("access-token", "refresh-token", 1800, 2592000)
                )));

        mockMvc.perform(post("/api/auth/sso/google/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalId": "external-1",
                                  "email": "user@example.com",
                                  "displayName": "Google User",
                                  "idToken": "id-token",
                                  "deviceId": "device-1",
                                  "platform": "android"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registered").value(true))
                .andExpect(jsonPath("$.name").value("민지"))
                .andExpect(jsonPath("$.gender").value("F"))
                .andExpect(jsonPath("$.birthYear").value(1995))
                .andExpect(jsonPath("$.accessToken").value("access-token"))
                .andExpect(jsonPath("$.refreshToken").value("refresh-token"));
    }

    @DisplayName("미가입 SSO 계정 로그인은 미등록 상태를 반환한다")
    @Test
    void loginReturnsUnregisteredWhenMemberDoesNotExist() throws Exception {
        given(authSessionService.login(eq("google"), eq("verified-subject"), any())).willReturn(Optional.empty());

        mockMvc.perform(post("/api/auth/sso/google/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalId": "external-1",
                                  "email": "user@example.com",
                                  "idToken": "id-token",
                                  "deviceId": "device-1",
                                  "platform": "ios"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registered").value(false))
                .andExpect(jsonPath("$.accessToken").doesNotExist());
    }

    @DisplayName("검증되지 않은 SSO ID Token으로는 로그인 토큰을 발급하지 않는다")
    @Test
    void loginRejectsInvalidIdToken() throws Exception {
        given(ssoIdentityVerifier.verify("google", "invalid-token"))
                .willThrow(new ApiAuthenticationException("SSO ID Token이 올바르지 않습니다."));

        mockMvc.perform(post("/api/auth/sso/google/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalId": "spoofed-member",
                                  "email": "spoofed@example.com",
                                  "idToken": "invalid-token",
                                  "deviceId": "device-1",
                                  "platform": "android"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("SSO ID Token이 올바르지 않습니다."));

        verifyNoInteractions(authSessionService);
    }

    @DisplayName("SSO 로그인 ID Token이 누락되면 400을 반환한다")
    @Test
    void loginRejectsMissingIdToken() throws Exception {
        mockMvc.perform(post("/api/auth/sso/google/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalId": "",
                                  "email": "user@example.com"
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @DisplayName("SSO 로그인 deviceId가 누락되면 400을 반환한다")
    @Test
    void loginRejectsMissingDeviceId() throws Exception {
        mockMvc.perform(post("/api/auth/sso/google/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalId": "external-1",
                                  "email": "user@example.com",
                                  "platform": "android"
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @DisplayName("SSO 로그인 platform이 허용값이 아니면 400을 반환한다")
    @Test
    void loginRejectsUnsupportedPlatform() throws Exception {
        mockMvc.perform(post("/api/auth/sso/google/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalId": "external-1",
                                  "email": "user@example.com",
                                  "deviceId": "device-1",
                                  "platform": "windows"
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @DisplayName("유효하지 않은 Refresh Token 갱신은 401을 반환한다")
    @Test
    void refreshRejectsInvalidTokenAsUnauthorized() throws Exception {
        given(refreshTokenService.rotate("invalid-refresh-token"))
                .willThrow(new ApiAuthenticationException("Refresh token이 올바르지 않습니다."));

        mockMvc.perform(post("/api/auth/sso/token/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"refreshToken":"invalid-refresh-token"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Refresh token이 올바르지 않습니다."));
    }

    @DisplayName("SSO 회원가입은 계정 정보와 프로필 command를 서비스에 전달한다")
    @Test
    void signUpPassesSsoAccountAndProfileCommand() throws Exception {
        MemberProfile profile = MemberProfile.create(
                "google",
                "external-1",
                "user@example.com",
                "Google User",
                "민지",
                "F",
                1995
        );
        given(authSessionService.signUp(eq("google"), any(), any(), any(), any()))
                .willReturn(new AuthSessionResult(
                        profile,
                        new AuthTokenPair("access-token", "refresh-token", 1800, 2592000)
                ));

        mockMvc.perform(post("/api/auth/sso/google/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalId": "external-1",
                                  "email": "user@example.com",
                                  "displayName": "Google User",
                                  "idToken": "id-token",
                                  "name": "민지",
                                  "gender": "F",
                                  "birthYear": 1995,
                                  "deviceId": "device-1",
                                  "platform": "android",
                                  "requiredConsentDocumentIds": [
                                    "11111111-1111-1111-1111-111111111111"
                                  ]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("민지"))
                .andExpect(jsonPath("$.gender").value("F"))
                .andExpect(jsonPath("$.birthYear").value(1995))
                .andExpect(jsonPath("$.accessToken").value("access-token"))
                .andExpect(jsonPath("$.refreshToken").value("refresh-token"));

        ArgumentCaptor<SsoAccount> accountCaptor = ArgumentCaptor.forClass(SsoAccount.class);
        ArgumentCaptor<MemberProfileCommand> profileCaptor = ArgumentCaptor.forClass(MemberProfileCommand.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Set<UUID>> consentIdsCaptor = ArgumentCaptor.forClass(Set.class);
        verify(authSessionService).signUp(
                eq("google"),
                accountCaptor.capture(),
                profileCaptor.capture(),
                any(),
                consentIdsCaptor.capture()
        );
        org.assertj.core.api.Assertions.assertThat(accountCaptor.getValue().externalId()).isEqualTo("verified-subject");
        org.assertj.core.api.Assertions.assertThat(accountCaptor.getValue().email()).isEqualTo("verified@example.com");
        org.assertj.core.api.Assertions.assertThat(profileCaptor.getValue().name()).isEqualTo("민지");
        org.assertj.core.api.Assertions.assertThat(profileCaptor.getValue().gender()).isEqualTo("F");
        org.assertj.core.api.Assertions.assertThat(profileCaptor.getValue().birthYear()).isEqualTo(1995);
        org.assertj.core.api.Assertions.assertThat(consentIdsCaptor.getValue()).containsExactly(
                UUID.fromString("11111111-1111-1111-1111-111111111111")
        );
    }

    @DisplayName("SSO 회원가입 필수 동의 문서 ID가 누락되면 400을 반환한다")
    @Test
    void signUpRejectsMissingRequiredConsentDocumentIds() throws Exception {
        mockMvc.perform(post("/api/auth/sso/google/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "idToken": "id-token",
                                  "name": "민지",
                                  "deviceId": "device-1",
                                  "platform": "android"
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(authSessionService);
    }

    @DisplayName("SSO 회원가입 gender가 허용값이 아니면 400을 반환한다")
    @Test
    void signUpRejectsInvalidGender() throws Exception {
        mockMvc.perform(post("/api/auth/sso/google/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalId": "external-1",
                                  "email": "user@example.com",
                                  "name": "민지",
                                  "gender": "X"
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

}
