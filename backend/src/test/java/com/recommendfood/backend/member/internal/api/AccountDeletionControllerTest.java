package com.recommendfood.backend.member.internal.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.recommendfood.backend.common.ApiAuthenticationException;
import com.recommendfood.backend.common.JwtTokenService;
import com.recommendfood.backend.common.SsoProperties;
import com.recommendfood.backend.member.internal.application.HistoryUsageConsentQueryService;
import com.recommendfood.backend.member.internal.application.MemberService;
import com.recommendfood.backend.member.internal.application.SsoCredentials;
import com.recommendfood.backend.member.internal.application.SsoIdentityVerifier;
import com.recommendfood.backend.member.internal.records.SsoAccount;

@WebMvcTest(AccountDeletionController.class)
class AccountDeletionControllerTest {
    @Autowired MockMvc mockMvc;
    @MockitoBean SsoIdentityVerifier identityVerifier;
    @MockitoBean MemberService memberService;
    @MockitoBean SsoProperties properties;
    @MockitoBean JwtTokenService jwtTokenService;
    @MockitoBean HistoryUsageConsentQueryService historyUsageConsentQueryService;

    @Test
    void publicPageEscapesConfigurationAndDoesNotRequireAppSession() throws Exception {
        given(properties.googleClientId()).willReturn("client\"<script>");
        mockMvc.perform(get("/account-deletion"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(header().string("Cross-Origin-Opener-Policy", "same-origin-allow-popups"))
                .andExpect(content().string(containsString("메추리 계정 및 데이터 삭제")))
                .andExpect(content().string(containsString("client&quot;&lt;script&gt;")))
                .andExpect(content().string(not(containsString("{{GOOGLE_CLIENT_ID}}"))));
        verify(identityVerifier, never()).verify(any(), any());
    }

    @Test
    void verifiedIdentityIsTheOnlyDeletionTarget() throws Exception {
        given(identityVerifier.verify(eq("google"), any())).willReturn(new SsoAccount("verified-sub"));
        mockMvc.perform(post("/account-deletion/google").header("Origin", "https://api.meochuri.xyz").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"valid-id-token\",\"confirmDeletion\":true,\"externalId\":\"untrusted-sub\"}"))
                .andExpect(status().isNoContent())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().string(""));
        verify(identityVerifier).verify("google", new SsoCredentials("valid-id-token", null, null));
        verify(memberService).deleteGoogleAccount("verified-sub");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"idToken\":\"token\"}",
            "{\"idToken\":\"token\",\"confirmDeletion\":false}",
            "{\"idToken\":\"\",\"confirmDeletion\":true}"})
    void missingProofOrConfirmationCannotDelete(String body) throws Exception {
        mockMvc.perform(post("/account-deletion/google").header("Origin", "https://api.meochuri.xyz").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        verify(identityVerifier, never()).verify(any(), any());
        verify(memberService, never()).deleteGoogleAccount(any());
    }

    @Test
    void oversizedTokenIsRejectedBeforeVerification() throws Exception {
        mockMvc.perform(post("/account-deletion/google").header("Origin", "https://api.meochuri.xyz").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"" + "x".repeat(8193) + "\",\"confirmDeletion\":true}"))
                .andExpect(status().isBadRequest());
        verify(identityVerifier, never()).verify(any(), any());
    }

    @Test
    void invalidGoogleTokenCannotDelete() throws Exception {
        given(identityVerifier.verify(eq("google"), any()))
                .willThrow(new ApiAuthenticationException("SSO ID Token이 올바르지 않습니다."));
        mockMvc.perform(post("/account-deletion/google").header("Origin", "https://api.meochuri.xyz").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"invalid-id-token\",\"confirmDeletion\":true}"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().string(not(containsString("invalid-id-token"))));
        verify(memberService, never()).deleteGoogleAccount(any());
    }

    @Test
    void formEncodedRequestCannotTriggerDeletion() throws Exception {
        mockMvc.perform(post("/account-deletion/google").header("Origin", "https://api.meochuri.xyz").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .content("idToken=token&confirmDeletion=true"))
                .andExpect(status().isUnsupportedMediaType());
        verify(memberService, never()).deleteGoogleAccount(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "https://untrusted.example", "null"})
    void missingOrForeignOriginCannotDelete(String origin) throws Exception {
        var request = post("/account-deletion/google").contentType(MediaType.APPLICATION_JSON)
                .content("{\"idToken\":\"valid-id-token\",\"confirmDeletion\":true}");
        if (!origin.isEmpty()) request.header("Origin", origin);
        mockMvc.perform(request).andExpect(status().isForbidden());
        verify(identityVerifier, never()).verify(any(), any());
        verify(memberService, never()).deleteGoogleAccount(any());
    }

    @Test
    void malformedJsonCannotDeleteOrEchoCredential() throws Exception {
        mockMvc.perform(post("/account-deletion/google").header("Origin", "https://api.meochuri.xyz").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"synthetic-credential\",broken}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(not(containsString("synthetic-credential"))));
        verify(identityVerifier, never()).verify(any(), any());
        verify(memberService, never()).deleteGoogleAccount(any());
    }
}
