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
import com.recommendfood.backend.member.internal.application.AppleAuthorizationCodeExchanger;
import com.recommendfood.backend.member.internal.application.AppleAuthorizationGrant;
import com.recommendfood.backend.member.internal.application.AuthSessionService;
import com.recommendfood.backend.member.internal.application.RefreshTokenService;
import com.recommendfood.backend.member.internal.application.SsoIdentityVerifier;
import com.recommendfood.backend.member.internal.application.SsoCredentials;
import com.recommendfood.backend.member.internal.records.AuthTokenPair;
import com.recommendfood.backend.member.internal.records.AuthSessionResult;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.records.SsoAccount;

@WebMvcTest(AuthController.class)
class AuthControllerTest {

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"google", "apple"})
    void japaneseSignupForwardsNegotiatedLanguageToConsentTransaction(String provider) throws Exception {
        var language = com.recommendfood.common.localization.ContentLanguage.JAPANESE;
        var profile = MemberProfile.create(provider, "ja-account", null, null);
        var result = new AuthSessionResult(profile, new AuthTokenPair("access-token", "refresh-token", 1800, 2592000));
        String appleFields = "";
        if (provider.equals("apple")) {
            var account = new SsoAccount("apple-subject");
            var grant = new AppleAuthorizationGrant(account, "apple-refresh");
            given(ssoIdentityVerifier.verify(eq("apple"), any(SsoCredentials.class))).willReturn(account);
            given(appleAuthorizationCodeExchanger.exchange(any(), eq(account))).willReturn(grant);
            given(authSessionService.signUpWithAppleCredential(eq(grant), any(), any(), eq(language))).willReturn(result);
            appleFields = "\"authorizationCode\":\"code\",\"rawNonce\":\"0123456789abcdef0123456789abcdef\",";
        } else {
            given(authSessionService.signUp(eq("google"), any(), any(), any(), eq(language))).willReturn(result);
        }
        mockMvc.perform(post("/api/auth/sso/" + provider + "/signup").header("Accept-Language", "ja-JP")
                        .contentType(MediaType.APPLICATION_JSON).content("{" + appleFields + "\"idToken\":\"id-token\",\"deviceId\":\"test-device\",\"platform\":\"ios\",\"requiredConsentDocumentIds\":[\"11111111-1111-4111-8111-111111111111\"]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.accessToken").value("access-token"));
    }

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthSessionService authSessionService;

    @MockitoBean
    private RefreshTokenService refreshTokenService;

    @MockitoBean
    private SsoIdentityVerifier ssoIdentityVerifier;

    @MockitoBean
    private AppleAuthorizationCodeExchanger appleAuthorizationCodeExchanger;

    @BeforeEach
    void setUpIdentityVerifier() {
        given(ssoIdentityVerifier.verify(eq("google"), any(SsoCredentials.class)))
                .willReturn(new SsoAccount("verified-subject"));
    }

    @DisplayName("기존 SSO 회원 로그인은 프로필과 액세스 토큰을 반환한다")
    @Test
    void loginReturnsRegisteredProfileWithAccessToken() throws Exception {
        MemberProfile profile = MemberProfile.create(
                "google",
                "external-1",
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
                                  "idToken": "id-token",
                                  "deviceId": "device-1",
                                  "platform": "android"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registered").value(true))
                .andExpect(jsonPath("$.name").doesNotExist())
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
        given(ssoIdentityVerifier.verify(
                eq("google"),
                eq(new SsoCredentials("invalid-token", null, null))
        ))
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

    @DisplayName("Apple 로그인은 authorization code와 raw nonce를 요구한다")
    @Test
    void appleLoginRejectsMissingCredentials() throws Exception {
        mockMvc.perform(post("/api/auth/sso/apple/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "idToken": "id-token",
                                  "deviceId": "device-1",
                                  "platform": "ios"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed."));

        verifyNoInteractions(authSessionService);
    }

    @DisplayName("Apple 로그인은 iOS 플랫폼만 허용한다")
    @Test
    void appleLoginRejectsAndroidPlatform() throws Exception {
        mockMvc.perform(post("/api/auth/sso/apple/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "idToken": "id-token",
                                  "authorizationCode": "authorization-code",
                                  "rawNonce": "0123456789abcdef0123456789abcdef",
                                  "deviceId": "device-1",
                                  "platform": "android"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed."));

        verifyNoInteractions(authSessionService);
    }

    @DisplayName("미가입 Apple 계정 확인은 authorization code를 소비하지 않는다")
    @Test
    void appleLoginDoesNotExchangeCodeForUnregisteredAccount() throws Exception {
        SsoCredentials credentials = new SsoCredentials(
                "apple-id-token",
                "authorization-code",
                "0123456789abcdef0123456789abcdef"
        );
        given(ssoIdentityVerifier.verify("apple", credentials))
                .willReturn(new SsoAccount("apple-subject"));
        given(authSessionService.isRegistered("apple", "apple-subject")).willReturn(false);

        mockMvc.perform(post("/api/auth/sso/apple/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "idToken": "apple-id-token",
                                  "authorizationCode": "authorization-code",
                                  "rawNonce": "0123456789abcdef0123456789abcdef",
                                  "deviceId": "device-1",
                                  "platform": "ios"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registered").value(false));

        verify(ssoIdentityVerifier).verify("apple", credentials);
        verifyNoInteractions(appleAuthorizationCodeExchanger);
    }

    @DisplayName("등록된 Apple 계정은 authorization code 검증 후 로그인 토큰을 발급한다")
    @Test
    void appleLoginExchangesCodeBeforeIssuingSession() throws Exception {
        SsoCredentials credentials = new SsoCredentials(
                "apple-id-token",
                "authorization-code",
                "0123456789abcdef0123456789abcdef"
        );
        SsoAccount account = new SsoAccount("apple-subject");
        AppleAuthorizationGrant grant = new AppleAuthorizationGrant(account, "apple-refresh-token");
        MemberProfile profile = MemberProfile.create("apple", "apple-subject", null, null);
        given(ssoIdentityVerifier.verify("apple", credentials)).willReturn(account);
        given(authSessionService.isRegistered("apple", "apple-subject")).willReturn(true);
        given(appleAuthorizationCodeExchanger.exchange(credentials, account))
                .willReturn(grant);
        given(authSessionService.loginWithAppleCredential(eq(grant), any()))
                .willReturn(Optional.of(new AuthSessionResult(
                        profile,
                        new AuthTokenPair("access-token", "refresh-token", 1800, 2592000)
                )));

        mockMvc.perform(post("/api/auth/sso/apple/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "idToken": "apple-id-token",
                                  "authorizationCode": "authorization-code",
                                  "rawNonce": "0123456789abcdef0123456789abcdef",
                                  "deviceId": "device-1",
                                  "platform": "ios"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registered").value(true))
                .andExpect(jsonPath("$.accessToken").value("access-token"));

        verify(appleAuthorizationCodeExchanger).exchange(credentials, account);
        verify(authSessionService).loginWithAppleCredential(eq(grant), any());
    }

    @DisplayName("Apple 로그인은 raw nonce 누락을 거부한다")
    @Test
    void appleLoginRejectsMissingRawNonce() throws Exception {
        mockMvc.perform(post("/api/auth/sso/apple/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "idToken": "id-token",
                                  "authorizationCode": "authorization-code",
                                  "deviceId": "device-1",
                                  "platform": "ios"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed."));

        verifyNoInteractions(authSessionService);
    }

    @DisplayName("Google 로그인은 Apple 전용 credential을 허용하지 않는다")
    @Test
    void googleLoginRejectsAppleCredentials() throws Exception {
        mockMvc.perform(post("/api/auth/sso/google/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "idToken": "id-token",
                                  "authorizationCode": "authorization-code",
                                  "rawNonce": "0123456789abcdef0123456789abcdef",
                                  "deviceId": "device-1",
                                  "platform": "ios"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed."));

        verifyNoInteractions(authSessionService);
    }

    @DisplayName("Google 로그인은 raw nonce만 포함된 요청도 거부한다")
    @Test
    void googleLoginRejectsRawNonce() throws Exception {
        mockMvc.perform(post("/api/auth/sso/google/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "idToken": "id-token",
                                  "rawNonce": "0123456789abcdef0123456789abcdef",
                                  "deviceId": "device-1",
                                  "platform": "ios"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed."));

        verifyNoInteractions(authSessionService);
    }

    @DisplayName("등록되지 않은 provider는 401을 반환한다")
    @Test
    void loginRejectsUnknownProvider() throws Exception {
        given(ssoIdentityVerifier.verify(
                eq("unknown"),
                eq(new SsoCredentials("id-token", null, null))
        )).willThrow(new ApiAuthenticationException("지원하지 않는 SSO 제공자입니다."));

        mockMvc.perform(post("/api/auth/sso/unknown/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "idToken": "id-token",
                                  "deviceId": "device-1",
                                  "platform": "ios"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("지원하지 않는 SSO 제공자입니다."));

        verifyNoInteractions(authSessionService);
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

    @DisplayName("SSO 회원가입은 검증된 계정 식별자와 필수 문서 결정을 서비스에 전달한다")
    @Test
    void signUpPassesSsoAccountAndProfileCommand() throws Exception {
        MemberProfile profile = MemberProfile.create(
                "google",
                "external-1",
                null,
                null
        );
        given(authSessionService.signUp(eq("google"), any(), any(), any()))
                .willReturn(new AuthSessionResult(
                        profile,
                        new AuthTokenPair("access-token", "refresh-token", 1800, 2592000)
                ));

        mockMvc.perform(post("/api/auth/sso/google/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "idToken": "id-token",
                                  "deviceId": "device-1",
                                  "platform": "android",
                                  "requiredConsentDocumentIds": [
                                    "11111111-1111-1111-1111-111111111111"
                                  ]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").doesNotExist())
                .andExpect(jsonPath("$.gender").doesNotExist())
                .andExpect(jsonPath("$.birthYear").doesNotExist())
                .andExpect(jsonPath("$.accessToken").value("access-token"))
                .andExpect(jsonPath("$.refreshToken").value("refresh-token"));

        ArgumentCaptor<SsoAccount> accountCaptor = ArgumentCaptor.forClass(SsoAccount.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Set<UUID>> consentIdsCaptor = ArgumentCaptor.forClass(Set.class);
        verify(authSessionService).signUp(
                eq("google"),
                accountCaptor.capture(),
                any(),
                consentIdsCaptor.capture()
        );
        org.assertj.core.api.Assertions.assertThat(accountCaptor.getValue().externalId()).isEqualTo("verified-subject");
        org.assertj.core.api.Assertions.assertThat(consentIdsCaptor.getValue()).containsExactly(
                UUID.fromString("11111111-1111-1111-1111-111111111111")
        );
    }

    @DisplayName("Apple 회원가입은 authorization code 검증 후 회원을 생성한다")
    @Test
    void appleSignUpExchangesCodeBeforeCreatingMember() throws Exception {
        SsoCredentials credentials = new SsoCredentials(
                "apple-id-token",
                "authorization-code",
                "0123456789abcdef0123456789abcdef"
        );
        SsoAccount account = new SsoAccount("apple-subject");
        AppleAuthorizationGrant grant = new AppleAuthorizationGrant(account, "apple-refresh-token");
        MemberProfile profile = MemberProfile.create("apple", "apple-subject", null, null);
        given(ssoIdentityVerifier.verify("apple", credentials)).willReturn(account);
        given(appleAuthorizationCodeExchanger.exchange(credentials, account))
                .willReturn(grant);
        given(authSessionService.signUpWithAppleCredential(eq(grant), any(), any()))
                .willReturn(new AuthSessionResult(
                        profile,
                        new AuthTokenPair("access-token", "refresh-token", 1800, 2592000)
                ));

        mockMvc.perform(post("/api/auth/sso/apple/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "idToken": "apple-id-token",
                                  "authorizationCode": "authorization-code",
                                  "rawNonce": "0123456789abcdef0123456789abcdef",
                                  "deviceId": "device-1",
                                  "platform": "ios",
                                  "requiredConsentDocumentIds": [
                                    "11111111-1111-1111-1111-111111111111"
                                  ]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("access-token"));

        verify(appleAuthorizationCodeExchanger).exchange(credentials, account);
        verify(authSessionService).signUpWithAppleCredential(eq(grant), any(), any());
    }

    @DisplayName("Apple 회원가입은 authorization code에서 검증한 계정으로 처리한다")
    @Test
    void appleSignUpExchangesAuthorizationCode() throws Exception {
        SsoCredentials credentials = new SsoCredentials(
                "apple-id-token",
                "authorization-code",
                "0123456789abcdef0123456789abcdef"
        );
        SsoAccount account = new SsoAccount("apple-subject");
        AppleAuthorizationGrant grant = new AppleAuthorizationGrant(account, "apple-refresh-token");
        MemberProfile profile = MemberProfile.create("apple", "apple-subject", null, null);
        given(ssoIdentityVerifier.verify("apple", credentials)).willReturn(account);
        given(appleAuthorizationCodeExchanger.exchange(credentials, account))
                .willReturn(grant);
        given(authSessionService.signUpWithAppleCredential(eq(grant), any(), any()))
                .willReturn(new AuthSessionResult(
                        profile,
                        new AuthTokenPair("access-token", "refresh-token", 1800, 2592000)
                ));

        mockMvc.perform(post("/api/auth/sso/apple/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "idToken": "apple-id-token",
                                  "authorizationCode": "authorization-code",
                                  "rawNonce": "0123456789abcdef0123456789abcdef",
                                  "deviceId": "device-1",
                                  "platform": "ios",
                                  "requiredConsentDocumentIds": [
                                    "11111111-1111-1111-1111-111111111111"
                                  ]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("access-token"));

        verify(appleAuthorizationCodeExchanger).exchange(credentials, account);
    }

    @DisplayName("SSO 회원가입 필수 문서 ID가 누락되면 400을 반환한다")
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
