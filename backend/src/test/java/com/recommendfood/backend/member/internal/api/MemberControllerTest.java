package com.recommendfood.backend.member.internal.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.recommendfood.backend.member.internal.application.MemberService;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.records.MemberProfileCommand;
import com.recommendfood.backend.member.internal.records.MemberRecommendationPreferencesCommand;

@WebMvcTest(MemberController.class)
class MemberControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MemberService memberService;

    @DisplayName("프로필 수정은 요청 본문을 command로 전달하고 수정 결과를 반환한다")
    @Test
    void updateProfilePassesProfileCommandAndReturnsUpdatedProfile() throws Exception {
        MemberProfile profile = MemberProfile.create(
                "google",
                "external-1",
                "user@example.com",
                "Google User",
                "준",
                "M",
                1990
        );
        given(memberService.updateProfile(eq("google"), eq("external-1"), any())).willReturn(profile);

        mockMvc.perform(patch("/api/me/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "provider": "google",
                                  "externalId": "external-1",
                                  "email": "user@example.com",
                                  "name": "준",
                                  "gender": "M",
                                  "birthYear": 1990
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("준"))
                .andExpect(jsonPath("$.gender").value("M"))
                .andExpect(jsonPath("$.birthYear").value(1990));

        ArgumentCaptor<MemberProfileCommand> profileCaptor = ArgumentCaptor.forClass(MemberProfileCommand.class);
        verify(memberService).updateProfile(eq("google"), eq("external-1"), profileCaptor.capture());
        org.assertj.core.api.Assertions.assertThat(profileCaptor.getValue().name()).isEqualTo("준");
        org.assertj.core.api.Assertions.assertThat(profileCaptor.getValue().gender()).isEqualTo("M");
        org.assertj.core.api.Assertions.assertThat(profileCaptor.getValue().birthYear()).isEqualTo(1990);
    }

    @DisplayName("프로필 수정 이름이 최대 길이를 초과하면 400을 반환한다")
    @Test
    void updateProfileRejectsTooLongName() throws Exception {
        mockMvc.perform(patch("/api/me/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "provider": "google",
                                  "externalId": "external-1",
                                  "email": "user@example.com",
                                  "name": "12345678901"
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @DisplayName("추천 선호도 조회는 현재 요리 유형과 카테고리 선호도를 반환한다")
    @Test
    void recommendationPreferencesReturnsCurrentPreferences() throws Exception {
        given(memberService.getRecommendationPreferences("google", "external-1"))
                .willReturn(new MemberRecommendationPreferencesCommand(Set.of("KR", "JP"), Set.of("SOUP")));

        mockMvc.perform(post("/api/me/profile/recommendation-preferences")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "provider": "google",
                                  "externalId": "external-1",
                                  "email": "user@example.com"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cuisineTypeCodes", org.hamcrest.Matchers.containsInAnyOrder("KR", "JP")))
                .andExpect(jsonPath("$.categoryCodes[0]").value("SOUP"));
    }

    @DisplayName("추천 선호도 수정은 요리 유형과 카테고리 코드를 command로 전달한다")
    @Test
    void updateRecommendationPreferencesPassesPreferenceCommand() throws Exception {
        given(memberService.updateRecommendationPreferences(eq("google"), eq("external-1"), any()))
                .willReturn(new MemberRecommendationPreferencesCommand(Set.of("KR"), Set.of("SOUP", "RICE")));

        mockMvc.perform(patch("/api/me/profile/recommendation-preferences")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "provider": "google",
                                  "externalId": "external-1",
                                  "email": "user@example.com",
                                  "cuisineTypeCodes": ["KR"],
                                  "categoryCodes": ["SOUP", "RICE"]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cuisineTypeCodes[0]").value("KR"))
                .andExpect(jsonPath("$.categoryCodes", org.hamcrest.Matchers.containsInAnyOrder("SOUP", "RICE")));

        ArgumentCaptor<MemberRecommendationPreferencesCommand> preferencesCaptor =
                ArgumentCaptor.forClass(MemberRecommendationPreferencesCommand.class);
        verify(memberService).updateRecommendationPreferences(eq("google"), eq("external-1"), preferencesCaptor.capture());
        org.assertj.core.api.Assertions.assertThat(preferencesCaptor.getValue().cuisineTypeCodes()).containsExactly("KR");
        org.assertj.core.api.Assertions.assertThat(preferencesCaptor.getValue().categoryCodes()).containsExactlyInAnyOrder("SOUP", "RICE");
    }
}
