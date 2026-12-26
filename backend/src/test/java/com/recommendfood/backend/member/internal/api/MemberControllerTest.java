package com.recommendfood.backend.member.internal.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Set;
import java.util.UUID;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import com.recommendfood.backend.common.JwtTokenService;
import com.recommendfood.backend.member.internal.application.MemberService;
import com.recommendfood.backend.member.HistoryUsageConsentStatus;
import com.recommendfood.backend.member.internal.application.HistoryUsageConsentCommandService;
import com.recommendfood.backend.member.internal.application.HistoryUsageConsentQueryService;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.records.MemberRecommendationPreferencesCommand;

@WebMvcTest(MemberController.class)
class MemberControllerTest {

    @Test
    void japaneseLegacyHistoryWriteCannotBypassPublishedPresentationCheck() throws Exception {
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);
        var command = new com.recommendfood.backend.member.internal.records.HistoryUsageConsentCommand(true, "v1");
        given(optionalConsentService.updateJapaneseHistoryUsage(MEMBER_ID, command))
                .willThrow(new com.recommendfood.backend.common.localization.ContentLanguageUnavailableException());
        mockMvc.perform(put("/api/me/privacy/history-usage-consent").header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                        .header("Accept-Language", "ja").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"consented\":true,\"policyVersion\":\"v1\"}"))
                .andExpect(status().isServiceUnavailable());
        org.mockito.Mockito.verifyNoInteractions(historyUsageConsentCommandService);
    }

    @Test
    void japaneseLegacyHistoryWriteReturnsExistingResponseContract() throws Exception {
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);
        given(historyUsageConsentQueryService.getConsentStatus(MEMBER_ID))
                .willReturn(new HistoryUsageConsentStatus(true, "v1", "v1", Instant.parse("2026-12-13T00:00:00Z"), null, null));
        mockMvc.perform(put("/api/me/privacy/history-usage-consent").header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                        .header("Accept-Language", "ja").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"consented\":true,\"policyVersion\":\"v1\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.consented").value(true));
        verify(optionalConsentService).updateJapaneseHistoryUsage(MEMBER_ID,
                new com.recommendfood.backend.member.internal.records.HistoryUsageConsentCommand(true, "v1"));
        org.mockito.Mockito.verifyNoInteractions(historyUsageConsentCommandService);
    }
    @MockitoBean
    private com.recommendfood.backend.member.internal.application.OptionalConsentService optionalConsentService;
    private static final String AUTHORIZATION = "Bearer access-token";
    private static final UUID MEMBER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Autowired MockMvc mockMvc;
    @MockitoBean MemberService memberService;
    @MockitoBean JwtTokenService jwtTokenService;
    @MockitoBean HistoryUsageConsentQueryService historyUsageConsentQueryService;
    @MockitoBean HistoryUsageConsentCommandService historyUsageConsentCommandService;

    @DisplayName("프로필 조회는 JWT의 회원 ID를 사용한다")
    @Test
    void profileUsesMemberIdFromJwt() throws Exception {
        MemberProfile profile = MemberProfile.create("google", "external", null, null);
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);
        given(memberService.getProfile(MEMBER_ID)).willReturn(profile);

        mockMvc.perform(get("/api/me/profile").header(HttpHeaders.AUTHORIZATION, AUTHORIZATION))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").doesNotExist());
    }

    @DisplayName("프로필 수정은 JWT의 회원 ID를 사용한다")
    @Test
    void updateProfileUsesMemberIdFromJwt() throws Exception {
        MemberProfile profile = MemberProfile.create("google", "external", "M", 1990);
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);
        given(memberService.updateProfile(eq(MEMBER_ID), any())).willReturn(profile);

        mockMvc.perform(patch("/api/me/profile")
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"gender\":\"M\",\"birthYear\":1990}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").doesNotExist())
                .andExpect(jsonPath("$.gender").value("M"))
                .andExpect(jsonPath("$.birthYear").value(1990));

        verify(memberService).updateProfile(eq(MEMBER_ID), any());
    }

    @DisplayName("추천 선호도 조회는 JWT의 회원 ID를 사용한다")
    @Test
    void recommendationPreferencesUsesMemberIdFromJwt() throws Exception {
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);
        given(memberService.getRecommendationPreferences(MEMBER_ID))
                .willReturn(new MemberRecommendationPreferencesCommand(Set.of("KR"), Set.of("SOUP")));

        mockMvc.perform(get("/api/me/profile/recommendation-preferences")
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cuisineTypeCodes[0]").value("KR"));
    }

    @DisplayName("추천 선호도 수정은 JWT의 회원 ID를 사용한다")
    @Test
    void updateRecommendationPreferencesUsesMemberIdFromJwt() throws Exception {
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);
        given(memberService.updateRecommendationPreferences(eq(MEMBER_ID), any()))
                .willReturn(new MemberRecommendationPreferencesCommand(Set.of("KR"), Set.of("SOUP")));

        mockMvc.perform(patch("/api/me/profile/recommendation-preferences")
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cuisineTypeCodes\":[\"KR\"],\"categoryCodes\":[\"SOUP\"]}"))
                .andExpect(status().isOk());
    }

    @DisplayName("이력 활용 동의 상태 조회는 JWT 회원 ID를 사용한다")
    @Test
    void historyUsageConsentUsesMemberIdFromJwt() throws Exception {
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);
        given(historyUsageConsentQueryService.getConsentStatus(MEMBER_ID)).willReturn(
                new HistoryUsageConsentStatus(
                        false,
                        null,
                        "privacy-v1",
                        null,
                        null,
                        null
                )
        );

        mockMvc.perform(get("/api/me/privacy/history-usage-consent")
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.consented").value(false))
                .andExpect(jsonPath("$.currentPolicyVersion").value("privacy-v1"));
    }

    @DisplayName("이력 활용 동의 변경은 동의 여부와 정책 버전을 전달한다")
    @Test
    void updateHistoryUsageConsentUsesMemberIdFromJwt() throws Exception {
        Instant agreedAt = Instant.parse("2026-08-02T00:00:00Z");
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);
        given(historyUsageConsentCommandService.updateConsent(eq(MEMBER_ID), any())).willReturn(
                new HistoryUsageConsentStatus(
                        true,
                        "privacy-v1",
                        "privacy-v1",
                        agreedAt,
                        null,
                        agreedAt
                )
        );

        mockMvc.perform(put("/api/me/privacy/history-usage-consent")
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"consented\":true,\"policyVersion\":\"privacy-v1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.consented").value(true))
                .andExpect(jsonPath("$.policyVersion").value("privacy-v1"))
                .andExpect(jsonPath("$.agreedAt").value("2026-08-02T00:00:00Z"));

        verify(historyUsageConsentCommandService).updateConsent(eq(MEMBER_ID), any());
    }

    @DisplayName("이력 활용 동의 변경에서 동의 여부는 필수다")
    @Test
    void updateHistoryUsageConsentRequiresConsentFlag() throws Exception {
        mockMvc.perform(put("/api/me/privacy/history-usage-consent")
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"policyVersion\":\"privacy-v1\"}"))
                .andExpect(status().isBadRequest());

        verify(historyUsageConsentCommandService, never()).updateConsent(any(), any());
    }

    @DisplayName("회원 탈퇴는 JWT의 회원 ID를 사용한다")
    @Test
    void deleteAccountUsesMemberIdFromJwt() throws Exception {
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);

        mockMvc.perform(delete("/api/me").header(HttpHeaders.AUTHORIZATION, AUTHORIZATION))
                .andExpect(status().isNoContent());

        verify(memberService).deleteAccount(MEMBER_ID);
    }
}
