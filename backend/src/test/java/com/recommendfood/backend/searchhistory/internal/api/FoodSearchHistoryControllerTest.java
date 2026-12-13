package com.recommendfood.backend.searchhistory.internal.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.recommendfood.backend.common.ApiAuthenticationException;
import com.recommendfood.backend.common.JwtTokenService;
import com.recommendfood.backend.searchhistory.internal.application.FoodSelectionEventService;
import com.recommendfood.backend.searchhistory.internal.application.FoodRecommendationEventService;
import com.recommendfood.backend.searchhistory.internal.application.FoodSelectionRecordResult;
import com.recommendfood.backend.searchhistory.internal.application.FoodSearchHistoryService;
import com.recommendfood.backend.searchhistory.internal.application.FoodSearchRecordResult;

@WebMvcTest(FoodSearchHistoryController.class)
class FoodSearchHistoryControllerTest {

    private static final String AUTHORIZATION = "Bearer access-token";
    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID SESSION_ID =
            UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID EVENT_ID =
            UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final Instant SEARCHED_AT = Instant.parse("2026-07-25T12:00:00Z");
    private static final Instant OCCURRED_AT = Instant.parse("2026-07-27T12:00:00Z");

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    FoodSearchHistoryService service;

    @MockitoBean
    FoodSelectionEventService selectionEventService;

    @MockitoBean
    FoodRecommendationEventService recommendationEventService;

    @MockitoBean
    JwtTokenService jwtTokenService;

    @Test
    void internalJapaneseRequestUsesServerLanguageInCommand() {
        var ja = com.recommendfood.common.localization.ContentLanguage.JAPANESE;
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);
        given(service.record(eq(MEMBER_ID), any()))
                .willReturn(new FoodSearchRecordResult(SESSION_ID, false, SEARCHED_AT));
        var controller = new FoodSearchHistoryController(service, selectionEventService,
                recommendationEventService, jwtTokenService);
        controller.record(AUTHORIZATION,
                new com.recommendfood.backend.searchhistory.internal.records.FoodSearchRecordRequest(
                        "すし", null, null, null, 1), ja);
        var command = org.mockito.ArgumentCaptor.forClass(
                com.recommendfood.backend.searchhistory.internal.application.FoodSearchRecordCommand.class);
        verify(service).record(eq(MEMBER_ID), command.capture());
        org.assertj.core.api.Assertions.assertThat(command.getValue().language()).isEqualTo(ja);
        org.assertj.core.api.Assertions.assertThat(command.getValue().query()).isEqualTo("すし");
    }

    @DisplayName("확정 검색을 저장하고 검색 세션 응답을 반환한다")
    @Test
    void recordsConfirmedSearch() throws Exception {
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);
        given(service.record(eq(MEMBER_ID), any()))
                .willReturn(new FoodSearchRecordResult(SESSION_ID, false, SEARCHED_AT));

        mockMvc.perform(post("/api/me/food-searches")
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "query": "라멘",
                                  "cuisineTypeCodes": ["JP"],
                                  "categoryCodes": ["NOODLE"],
                                  "tagCodes": ["HOT"],
                                  "resultCount": 5
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.searchSessionId").value(SESSION_ID.toString()))
                .andExpect(jsonPath("$.duplicate").value(false))
                .andExpect(jsonPath("$.searchedAt").value(SEARCHED_AT.toString()));

        verify(service).record(eq(MEMBER_ID), any());
    }

    @DisplayName("미동의 확정 검색은 미저장 성공 응답을 반환한다")
    @Test
    void returnsNotRecordedResponseForSearchWithoutConsent() throws Exception {
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);
        given(service.record(eq(MEMBER_ID), any()))
                .willReturn(FoodSearchRecordResult.notRecorded());

        mockMvc.perform(post("/api/me/food-searches")
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"query":"라멘","resultCount":5}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recorded").value(false))
                .andExpect(jsonPath("$.searchSessionId").doesNotExist())
                .andExpect(jsonPath("$.searchedAt").doesNotExist());
    }

    @DisplayName("음수 검색 결과 개수는 400을 반환한다")
    @Test
    void rejectsNegativeResultCount() throws Exception {
        mockMvc.perform(post("/api/me/food-searches")
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"query":"라멘","resultCount":-1}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed."));
    }

    @DisplayName("검색 결과 개수를 누락하면 400을 반환한다")
    @Test
    void rejectsMissingResultCount() throws Exception {
        mockMvc.perform(post("/api/me/food-searches")
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"query":"라멘"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed."));
    }

    @DisplayName("검색어와 필터가 모두 비어 있으면 400을 반환한다")
    @Test
    void rejectsEmptySearchCondition() throws Exception {
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);
        given(service.record(eq(MEMBER_ID), any()))
                .willThrow(new IllegalArgumentException("검색어 또는 검색 필터가 하나 이상 필요합니다."));

        mockMvc.perform(post("/api/me/food-searches")
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"query":"","resultCount":0}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("검색어 또는 검색 필터가 하나 이상 필요합니다."));
    }

    @DisplayName("검색어가 100자를 초과하면 400을 반환한다")
    @Test
    void rejectsTooLongQuery() throws Exception {
        mockMvc.perform(post("/api/me/food-searches")
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"query":"%s","resultCount":0}
                                """.formatted("가".repeat(101))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed."));
    }

    @DisplayName("유효하지 않은 인증 토큰은 401을 반환한다")
    @Test
    void rejectsInvalidAccessToken() throws Exception {
        given(jwtTokenService.extractMemberId("invalid"))
                .willThrow(new ApiAuthenticationException("인증 토큰이 없습니다."));

        mockMvc.perform(post("/api/me/food-searches")
                        .header(HttpHeaders.AUTHORIZATION, "invalid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"query":"라멘","resultCount":0}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("인증 토큰이 없습니다."));
    }

    @DisplayName("확정 검색 결과의 음식 선택 이벤트를 저장한다")
    @Test
    void recordsFoodSelection() throws Exception {
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);
        given(selectionEventService.record(eq(MEMBER_ID), eq(SESSION_ID), any()))
                .willReturn(new FoodSelectionRecordResult(EVENT_ID, false, OCCURRED_AT));

        mockMvc.perform(post("/api/me/food-searches/{sessionId}/selections", SESSION_ID)
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "eventId": "%s",
                                  "foodId": 10,
                                  "position": 0
                                }
                                """.formatted(EVENT_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventId").value(EVENT_ID.toString()))
                .andExpect(jsonPath("$.duplicate").value(false))
                .andExpect(jsonPath("$.occurredAt").value(OCCURRED_AT.toString()));

        verify(selectionEventService).record(eq(MEMBER_ID), eq(SESSION_ID), any());
    }

    @DisplayName("미동의 검색 선택은 미저장 성공 응답을 반환한다")
    @Test
    void returnsNotRecordedResponseForSearchSelectionWithoutConsent() throws Exception {
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);
        given(selectionEventService.record(eq(MEMBER_ID), eq(SESSION_ID), any()))
                .willReturn(FoodSelectionRecordResult.notRecorded(EVENT_ID));

        mockMvc.perform(post("/api/me/food-searches/{sessionId}/selections", SESSION_ID)
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "eventId": "%s",
                                  "foodId": 10,
                                  "position": 0
                                }
                                """.formatted(EVENT_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recorded").value(false))
                .andExpect(jsonPath("$.eventId").value(EVENT_ID.toString()))
                .andExpect(jsonPath("$.occurredAt").doesNotExist());
    }

    @DisplayName("선택 이벤트 필수 필드를 누락하면 400을 반환한다")
    @Test
    void rejectsMissingFoodSelectionFields() throws Exception {
        mockMvc.perform(post("/api/me/food-searches/{sessionId}/selections", SESSION_ID)
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed."));
    }

    @DisplayName("선택 이벤트의 음식 ID와 위치가 유효하지 않으면 400을 반환한다")
    @Test
    void rejectsInvalidFoodSelectionValues() throws Exception {
        mockMvc.perform(post("/api/me/food-searches/{sessionId}/selections", SESSION_ID)
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "eventId": "%s",
                                  "foodId": 0,
                                  "position": -1
                                }
                                """.formatted(EVENT_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed."));
    }

    @DisplayName("검색·추천 선택은 동일한 필수값과 숫자 경계를 검증한다")
    @ParameterizedTest
    @CsvSource(value = {
            "false|false|10|0|eventId", "true|false|10|0|eventId",
            "false|true|null|0|foodId", "true|true|null|0|foodId",
            "false|true|0|0|foodId", "true|true|0|0|foodId",
            "false|true|-1|0|foodId", "true|true|-1|0|foodId",
            "false|true|10|null|position", "true|true|10|null|position",
            "false|true|10|-1|position", "true|true|10|-1|position"
    }, delimiter = '|')
    void validatesSharedSelectionRequest(
            boolean recommendation, boolean hasEventId, String foodId, String position, String field
    ) throws Exception {
        String path = "/api/me/food-searches/"
                + (recommendation ? "recommendation-exposures/" : "") + SESSION_ID + "/selections";
        String eventId = hasEventId ? "\"" + EVENT_ID + "\"" : "null";

        mockMvc.perform(post(path)
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventId\":%s,\"foodId\":%s,\"position\":%s}".formatted(eventId, foodId, position)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed."))
                .andExpect(jsonPath("$.fields[0].field").value(field));
        verifyNoInteractions(selectionEventService, recommendationEventService);
    }

    @DisplayName("추천 노출 결과의 음식 선택 이벤트를 저장한다")
    @Test
    void recordsRecommendationSelection() throws Exception {
        UUID exposureId =
                UUID.fromString("44444444-4444-4444-4444-444444444444");
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);
        given(recommendationEventService.recordSelection(
                MEMBER_ID,
                exposureId,
                EVENT_ID,
                10L,
                1
        )).willReturn(new FoodSelectionRecordResult(
                EVENT_ID,
                false,
                OCCURRED_AT
        ));

        mockMvc.perform(post(
                        "/api/me/food-searches/recommendation-exposures/{exposureId}/selections",
                        exposureId
                )
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "eventId": "%s",
                                  "foodId": 10,
                                  "position": 1
                                }
                                """.formatted(EVENT_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventId").value(EVENT_ID.toString()))
                .andExpect(jsonPath("$.duplicate").value(false))
                .andExpect(jsonPath("$.occurredAt").value(OCCURRED_AT.toString()));
    }

    @DisplayName("미동의 추천 선택은 미저장 성공 응답을 반환한다")
    @Test
    void returnsNotRecordedResponseForRecommendationSelectionWithoutConsent()
            throws Exception {
        UUID exposureId =
                UUID.fromString("44444444-4444-4444-4444-444444444444");
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);
        given(recommendationEventService.recordSelection(
                MEMBER_ID,
                exposureId,
                EVENT_ID,
                10L,
                1
        )).willReturn(FoodSelectionRecordResult.notRecorded(EVENT_ID));

        mockMvc.perform(post(
                        "/api/me/food-searches/recommendation-exposures/{exposureId}/selections",
                        exposureId
                )
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "eventId": "%s",
                                  "foodId": 10,
                                  "position": 1
                                }
                                """.formatted(EVENT_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recorded").value(false))
                .andExpect(jsonPath("$.eventId").value(EVENT_ID.toString()))
                .andExpect(jsonPath("$.occurredAt").doesNotExist());
    }
}
