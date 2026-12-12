package com.recommendfood.backend.food.internal.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.recommendfood.backend.common.JwtTokenService;
import com.recommendfood.backend.common.FoodImageUrlResolver;
import com.recommendfood.backend.food.FoodSummary;
import com.recommendfood.backend.food.MukbangVideoSummary;
import com.recommendfood.backend.food.internal.application.FoodOptionService;
import com.recommendfood.backend.food.internal.application.ConsentAwareFoodRecommendationService;
import com.recommendfood.backend.food.internal.application.FoodRecommendationResponseMapper;
import com.recommendfood.backend.food.internal.application.FoodResponseMapper;
import com.recommendfood.backend.food.internal.application.FoodService;
import com.recommendfood.backend.food.internal.records.FoodOptionResponse;
import com.recommendfood.backend.food.internal.records.FoodTagOptionResponse;
import com.recommendfood.backend.food.internal.records.FoodRecommendationSummary;
import com.recommendfood.backend.food.internal.records.FoodRecommendationResult;
import com.recommendfood.backend.food.internal.records.FoodRecommendationType;
import com.recommendfood.backend.searchhistory.FoodRecommendationEventRecorder;

@WebMvcTest(controllers = FoodController.class,
        properties = "app.assets.food-images-base-url=https://cdn.example.test/")
@Import({FoodRecommendationResponseMapper.class, FoodResponseMapper.class, FoodImageUrlResolver.class})
class FoodControllerTest {

    @Test
    void searchReturnsMoreThanTwentyResults() throws Exception {
        var foods = java.util.stream.LongStream.rangeClosed(1, 25)
                .mapToObj(id -> new FoodRecommendationSummary(id, "JP", "NOODLE",
                        "Ramen " + id, "Noodle soup", "/assets/images/foods/ramen.png"))
                .toList();
        given(foodService.searchFoods("", null, null, null)).willReturn(foods);

        mockMvc.perform(get("/api/foods/search"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(25))
                .andExpect(jsonPath("$[24].id").value("25"));
    }

    @Test
    void searchCountReturnsUncappedCountAndPassesFilters() throws Exception {
        given(foodService.countSearchFoods("ramen", Set.of("JP"), Set.of("NOODLE"),
                Set.of("SPICY", "HOT"))).willReturn(42L);
        mockMvc.perform(get("/api/foods/search/count")
                        .param("query", "ramen").param("cuisineTypeCodes", "JP")
                        .param("categoryCodes", "NOODLE").param("tagCodes", "SPICY", "HOT"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(42));
        mockMvc.perform(get("/api/foods/search/count"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(0));
        verify(foodService).countSearchFoods("", null, null, null);
    }

    @Test
    @DisplayName("음식 이미지 파일은 Backend에서 직접 제공하지 않는다")
    void doesNotServeLocalFoodImages() throws Exception {
        mockMvc.perform(get("/assets/images/foods/kimchi-jeon.png"))
                .andExpect(status().isNotFound());
    }

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private FoodService foodService;

    @MockitoBean
    private FoodOptionService foodOptionService;

    @MockitoBean
    private JwtTokenService jwtTokenService;

    @MockitoBean
    private ConsentAwareFoodRecommendationService recommendationService;

    @MockitoBean
    private FoodRecommendationEventRecorder recommendationEventRecorder;

    @DisplayName("추천 옵션 조회는 요리 유형과 카테고리 옵션을 반환한다")
    @Test
    void recommendationOptionsReturnsCuisineTypesAndCategories() throws Exception {
        given(foodOptionService.cuisineTypes()).willReturn(List.of(new FoodOptionResponse("KR", "한식")));
        given(foodOptionService.categories()).willReturn(List.of(new FoodOptionResponse("SOUP", "국물")));

        mockMvc.perform(get("/api/foods/recommendation-options"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cuisineTypes[0].code").value("KR"))
                .andExpect(jsonPath("$.cuisineTypes[0].name").value("한식"))
                .andExpect(jsonPath("$.categories[0].code").value("SOUP"))
                .andExpect(jsonPath("$.categories[0].name").value("국물"));
    }

    @DisplayName("검색 옵션 조회는 요리 유형과 카테고리와 태그 옵션을 반환한다")
    @Test
    void searchOptionsReturnsCuisineTypesCategoriesAndTags() throws Exception {
        given(foodOptionService.cuisineTypes()).willReturn(List.of(new FoodOptionResponse("KR", "한식")));
        given(foodOptionService.categories()).willReturn(List.of(new FoodOptionResponse("SOUP", "국물")));
        given(foodOptionService.tags()).willReturn(List.of(new FoodTagOptionResponse("SPICY", "매운맛", "FLAVOR")));

        mockMvc.perform(get("/api/foods/search-options"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cuisineTypes[0].code").value("KR"))
                .andExpect(jsonPath("$.categories[0].code").value("SOUP"))
                .andExpect(jsonPath("$.tags[0].code").value("SPICY"))
                .andExpect(jsonPath("$.tags[0].name").value("매운맛"))
                .andExpect(jsonPath("$.tags[0].groupCode").value("FLAVOR"));
    }

    @DisplayName("추천 요청의 최근 음식 제외 조건을 전달한다")
    @Test
    void recommendationsPassExclusions() throws Exception {
        given(recommendationService.recommendExcluding(null, 10, null, null, Set.of(1L, 2L)))
                .willReturn(new FoodRecommendationResult(
                        FoodRecommendationType.COMMON_UNAUTHENTICATED, List.of()
                ));
        mockMvc.perform(get("/api/foods/recommendations")
                        .param("excludedFoodIds", "1", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
        verify(recommendationService).recommendExcluding(null, 10, null, null, Set.of(1L, 2L));
    }

    @Test
    void recommendationsRejectInvalidExclusions() throws Exception {
        for (String invalid : List.of("0", "-1", "text")) {
            mockMvc.perform(get("/api/foods/recommendations")
                            .param("excludedFoodIds", invalid))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
        }
        String[] tooManyIds = java.util.stream.LongStream.rangeClosed(1, 31)
                .mapToObj(Long::toString).toArray(String[]::new);
        mockMvc.perform(get("/api/foods/recommendations")
                        .param("excludedFoodIds", tooManyIds))
                .andExpect(status().isBadRequest());
    }

    @Test
    void emptyExclusionsKeepExistingRecommendationPath() throws Exception {
        given(recommendationService.recommend(null, 10, null, null))
                .willReturn(new FoodRecommendationResult(
                        FoodRecommendationType.COMMON_UNAUTHENTICATED, List.of()
                ));
        mockMvc.perform(get("/api/foods/recommendations").param("excludedFoodIds", ""))
                .andExpect(status().isOk());
        verify(recommendationService).recommend(null, 10, null, null);
    }

    @Test
    void emptyPersonalizedResultsDoNotRecordExposure() throws Exception {
        UUID memberId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        given(jwtTokenService.extractMemberId("Bearer access-token")).willReturn(memberId);
        given(recommendationService.recommendExcluding(memberId, 10, null, null, Set.of(1L)))
                .willReturn(new FoodRecommendationResult(
                        FoodRecommendationType.PERSONALIZED, List.of()
                ));
        mockMvc.perform(get("/api/foods/recommendations")
                        .header("Authorization", "Bearer access-token")
                        .param("excludedFoodIds", "1"))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("X-Recommendation-Exposure-Id"));
        org.mockito.Mockito.verifyNoInteractions(recommendationEventRecorder);
    }

    @DisplayName("최근 음식으로 보충된 최종 목록 순서대로 응답하고 노출을 기록한다")
    @Test
    void recordsExposureForFinalListIncludingRecentFoods() throws Exception {
        UUID memberId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        UUID exposureId = UUID.fromString("22222222-2222-2222-2222-222222222222");
        FoodRecommendationSummary unseen = new FoodRecommendationSummary(
                2L, "JP", "RICE", "텐동", "설명", "/images/2.webp"
        );
        FoodRecommendationSummary recent = new FoodRecommendationSummary(
                1L, "JP", "RICE", "규동", "설명", "/images/1.webp"
        );
        given(jwtTokenService.extractMemberId("Bearer access-token")).willReturn(memberId);
        given(recommendationService.recommendExcluding(memberId, 10, null, null, Set.of(1L)))
                .willReturn(new FoodRecommendationResult(
                        FoodRecommendationType.PERSONALIZED, List.of(unseen, recent)
                ));
        given(recommendationEventRecorder.recordExposure(
                memberId, List.of(2L, 1L)
        )).willReturn(Optional.of(exposureId));

        mockMvc.perform(get("/api/foods/recommendations")
                        .header("Authorization", "Bearer access-token")
                        .param("excludedFoodIds", "1"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Recommendation-Exposure-Id", exposureId.toString()))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value("2"))
                .andExpect(jsonPath("$[1].id").value("1"));
        verify(recommendationEventRecorder).recordExposure(memberId, List.of(2L, 1L));
    }

    @DisplayName("추천 음식 목록을 조회하면 필터를 전달하고 응답 포맷으로 반환한다")
    @Test
    void recommendationsReturnsMappedFoodsAndPassesFilters() throws Exception {
        given(recommendationService.recommend(eq(null), eq(3), any(), any()))
                .willReturn(new FoodRecommendationResult(
                        FoodRecommendationType.COMMON_UNAUTHENTICATED,
                        List.of(new FoodRecommendationSummary(
                        1L,
                        "KR",
                        "SOUP",
                        "Kimchi Jjigae",
                        "Spicy stew",
                        "https://example.com/kimchi.jpg"
                ))));

        mockMvc.perform(get("/api/foods/recommendations")
                        .param("limit", "3")
                        .param("cuisineTypeCodes", "KR", "JP")
                        .param("categoryCodes", "SOUP"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("1"))
                .andExpect(jsonPath("$[0].cuisineType").value("KR"))
                .andExpect(jsonPath("$[0].category").value("SOUP"))
                .andExpect(jsonPath("$[0].name").value("Kimchi Jjigae"))
                .andExpect(jsonPath("$[0].shortDescription").value("Spicy stew"))
                .andExpect(jsonPath("$[0].imageUrl").value("https://example.com/kimchi.jpg"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Set<String>> cuisineTypeCodesCaptor = ArgumentCaptor.forClass(Set.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Set<String>> categoryCodesCaptor = ArgumentCaptor.forClass(Set.class);
        verify(recommendationService).recommend(
                eq(null),
                eq(3),
                cuisineTypeCodesCaptor.capture(),
                categoryCodesCaptor.capture()
        );
        org.assertj.core.api.Assertions.assertThat(cuisineTypeCodesCaptor.getValue()).containsExactlyInAnyOrder("KR", "JP");
        org.assertj.core.api.Assertions.assertThat(categoryCodesCaptor.getValue()).containsExactly("SOUP");
    }

    @DisplayName("인증된 추천 요청은 회원 ID로 개인화 추천을 조회한다")
    @Test
    void authenticatedRecommendationsUsePersonalizedService() throws Exception {
        UUID memberId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        UUID exposureId = UUID.fromString("22222222-2222-2222-2222-222222222222");
        given(jwtTokenService.extractMemberId("Bearer token")).willReturn(memberId);
        given(recommendationService.recommend(
                eq(memberId),
                eq(2),
                any(),
                any()
        )).willReturn(new FoodRecommendationResult(
                FoodRecommendationType.PERSONALIZED,
                List.of(new FoodRecommendationSummary(
                2L,
                "JP",
                "NOODLE",
                "Ramen",
                "Noodle soup",
                "/assets/images/foods/ramen.png"
        ))));
        given(recommendationEventRecorder.recordExposure(memberId, List.of(2L)))
                .willReturn(Optional.of(exposureId));

        mockMvc.perform(get("/api/foods/recommendations")
                        .header("Authorization", "Bearer token")
                        .param("limit", "2")
                        .param("cuisineTypeCodes", "JP")
                        .param("categoryCodes", "NOODLE"))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        FoodController.RECOMMENDATION_EXPOSURE_ID_HEADER,
                        exposureId.toString()
                ))
                .andExpect(jsonPath("$[0].id").value("2"))
                .andExpect(jsonPath("$[0].imageUrl").value("https://cdn.example.test/assets/images/foods/webp-v1/ramen.webp"));

        verify(jwtTokenService).extractMemberId("Bearer token");
        verify(recommendationService).recommend(
                memberId,
                2,
                Set.of("JP"),
                Set.of("NOODLE")
        );
        verify(recommendationEventRecorder).recordExposure(memberId, List.of(2L));
    }

    @DisplayName("공백 인증 헤더는 비인증 무작위 추천으로 처리한다")
    @Test
    void blankAuthorizationUsesRandomRecommendations() throws Exception {
        given(recommendationService.recommend(null, 2, null, null)).willReturn(
                new FoodRecommendationResult(
                        FoodRecommendationType.COMMON_UNAUTHENTICATED,
                        List.of()
                )
        );

        mockMvc.perform(get("/api/foods/recommendations")
                        .header("Authorization", " ")
                        .param("limit", "2"))
                .andExpect(status().isOk());

        verify(recommendationService).recommend(null, 2, null, null);
        verify(jwtTokenService, never()).extractMemberId(any());
        verify(recommendationEventRecorder, never()).recordExposure(any(), any());
    }

    @DisplayName("미동의 회원의 공통 추천에는 노출 ID를 기록하지 않는다")
    @Test
    void memberWithoutConsentUsesCommonRecommendationWithoutExposure() throws Exception {
        UUID memberId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        given(jwtTokenService.extractMemberId("Bearer token")).willReturn(memberId);
        given(recommendationService.recommend(memberId, 2, null, null)).willReturn(
                new FoodRecommendationResult(
                        FoodRecommendationType.COMMON_NO_CONSENT,
                        List.of(new FoodRecommendationSummary(
                                1L,
                                "KR",
                                "SOUP",
                                "김치찌개",
                                "매콤한 찌개",
                                "/assets/images/foods/kimchi-stew.png"
                        ))
                )
        );

        mockMvc.perform(get("/api/foods/recommendations")
                        .header("Authorization", "Bearer token")
                        .param("limit", "2"))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist(
                        FoodController.RECOMMENDATION_EXPOSURE_ID_HEADER
                ))
                .andExpect(jsonPath("$[0].id").value("1"));

        verify(recommendationEventRecorder, never()).recordExposure(any(), any());
    }

    @DisplayName("추천 음식 조회 limit이 최대값을 초과하면 400을 반환한다")
    @Test
    void recommendationsRejectsLimitOverMaximum() throws Exception {
        mockMvc.perform(get("/api/foods/recommendations").param("limit", "11"))
                .andExpect(status().isBadRequest());
    }

    @DisplayName("음식 검색 요청은 검색어와 필터를 전달하고 결과를 응답 포맷으로 반환한다")
    @Test
    void searchReturnsMappedFoodsAndPassesQueryFilters() throws Exception {
        given(foodService.searchFoods(eq("ramen"), any(), any(), any()))
                .willReturn(List.of(new FoodRecommendationSummary(
                        2L,
                        "JP",
                        "NOODLE",
                        "Ramen",
                        "Noodle soup",
                        "/assets/images/foods/ramen.png"
                )));

        mockMvc.perform(get("/api/foods/search")
                        .param("query", "ramen")
                        .param("cuisineTypeCodes", "JP")
                        .param("categoryCodes", "NOODLE")
                        .param("tagCodes", "SPICY", "HOT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("2"))
                .andExpect(jsonPath("$[0].cuisineType").value("JP"))
                .andExpect(jsonPath("$[0].category").value("NOODLE"))
                .andExpect(jsonPath("$[0].name").value("Ramen"))
                .andExpect(jsonPath("$[0].imageUrl").value("https://cdn.example.test/assets/images/foods/webp-v1/ramen.webp"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Set<String>> tagCodesCaptor = ArgumentCaptor.forClass(Set.class);
        verify(foodService).searchFoods(eq("ramen"), eq(Set.of("JP")), eq(Set.of("NOODLE")), tagCodesCaptor.capture());
        org.assertj.core.api.Assertions.assertThat(tagCodesCaptor.getValue()).containsExactlyInAnyOrder("SPICY", "HOT");
    }

    @DisplayName("음식 상세 응답에는 englishName을 노출하지 않는다")
    @Test
    void foodDetailDoesNotExposeEnglishName() throws Exception {
        given(foodService.getFood(1L))
                .willReturn(new FoodSummary(
                        1L,
                        "Kimchi Jjigae",
                        "KR",
                        "SOUP",
                        "Spicy stew",
                        "A spicy kimchi stew.",
                        "/assets/images/foods/kimchi-jjigae.png",
                        List.of("SPICY"),
                        List.of(),
                        null
                ));

        mockMvc.perform(get("/api/foods/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.name").value("Kimchi Jjigae"))
                .andExpect(jsonPath("$.cuisineType").value("KR"))
                .andExpect(jsonPath("$.englishName").doesNotExist())
                .andExpect(jsonPath("$.imageUrl").value("https://cdn.example.test/assets/images/foods/webp-v1/kimchi-jjigae.webp"));
    }

    @DisplayName("먹방 영상 조회 파라미터를 생략하면 기본 정렬과 페이징을 적용한다")
    @Test
    void mukbangVideosUsesDefaultPagingAndSort() throws Exception {
        given(foodService.getMukbangVideos(1L, "latest", 0, 10))
                .willReturn(List.of(new MukbangVideoSummary(
                        "Best ramen",
                        "Creator",
                        "1 day ago",
                        "10K",
                        "100K",
                        "https://example.com/thumb.jpg",
                        "https://youtube.com/watch?v=video"
                )));

        mockMvc.perform(get("/api/foods/1/mukbang-videos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Best ramen"))
                .andExpect(jsonPath("$[0].creator").value("Creator"))
                .andExpect(jsonPath("$[0].thumbnailUrl").value("https://example.com/thumb.jpg"));
    }

    @DisplayName("먹방 영상 조회 size가 최대값을 초과하면 400을 반환한다")
    @Test
    void mukbangVideosRejectsSizeOverMaximum() throws Exception {
        mockMvc.perform(get("/api/foods/1/mukbang-videos").param("size", "51"))
                .andExpect(status().isBadRequest());
    }
}
