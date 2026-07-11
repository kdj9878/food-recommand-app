package com.recommendfood.backend.member.internal.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Set;
import java.util.UUID;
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
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.records.MemberRecommendationPreferencesCommand;

@WebMvcTest(MemberController.class)
class MemberControllerTest {
    private static final String AUTHORIZATION = "Bearer access-token";
    private static final UUID MEMBER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Autowired MockMvc mockMvc;
    @MockitoBean MemberService memberService;
    @MockitoBean JwtTokenService jwtTokenService;

    @DisplayName("프로필 조회는 JWT의 회원 ID를 사용한다")
    @Test
    void profileUsesMemberIdFromJwt() throws Exception {
        MemberProfile profile = MemberProfile.create("google", "external", "user@example.com", null, "회원", null, null);
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);
        given(memberService.getProfile(MEMBER_ID)).willReturn(profile);

        mockMvc.perform(get("/api/me/profile").header(HttpHeaders.AUTHORIZATION, AUTHORIZATION))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("회원"));
    }

    @DisplayName("프로필 수정은 JWT의 회원 ID를 사용한다")
    @Test
    void updateProfileUsesMemberIdFromJwt() throws Exception {
        MemberProfile profile = MemberProfile.create("google", "external", "user@example.com", null, "준", "M", 1990);
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);
        given(memberService.updateProfile(eq(MEMBER_ID), any())).willReturn(profile);

        mockMvc.perform(patch("/api/me/profile")
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"준\",\"gender\":\"M\",\"birthYear\":1990}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("준"));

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

    @DisplayName("회원 탈퇴는 JWT의 회원 ID를 사용한다")
    @Test
    void deleteAccountUsesMemberIdFromJwt() throws Exception {
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);

        mockMvc.perform(delete("/api/me").header(HttpHeaders.AUTHORIZATION, AUTHORIZATION))
                .andExpect(status().isNoContent());

        verify(memberService).deleteAccount(MEMBER_ID);
    }
}
