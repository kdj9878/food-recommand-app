package com.recommendfood.backend.food.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

import com.recommendfood.backend.food.FoodSummary;
import com.recommendfood.backend.food.MukbangVideoSummary;
import com.recommendfood.backend.food.internal.records.FoodRecommendationSummary;
import com.recommendfood.backend.food.internal.repository.FoodRepository;
import com.recommendfood.backend.food.internal.repository.MukbangVideoRepository;
import com.recommendfood.backend.searchhistory.FoodSearchPreferenceCandidate;
import com.recommendfood.backend.searchhistory.FoodSearchPreferenceScoreProvider;
import com.recommendfood.common.domain.Food;
import com.recommendfood.common.domain.MukbangVideo;
import com.recommendfood.common.localization.ContentLanguage;

@ExtendWith(MockitoExtension.class)
class FoodServiceTest {

    @Test
    void searchReturnsEveryMatchWithoutPagination() {
        Food food = mock(Food.class);
        FoodRecommendationSummary summary = recommendationSummary(3L);
        var matches = java.util.Collections.nCopies(25, food);
        given(foodRepository.searchFoods(eq("ramen"), any(), eq(0), any(), eq(0),
                any(), eq(0), eq(Pageable.unpaged()))).willReturn(matches);
        given(foodSummaryMapper.toRecommendationSummary(food)).willReturn(summary);

        assertThat(foodService.searchFoods("ramen", Set.of(), Set.of(), Set.of()))
                .hasSize(25).containsOnly(summary);
    }

    @Test
    void countsNormalizedConditionsWithoutResultLimit() {
        given(foodRepository.countSearchFoods("라멘", List.of("JP"), 1,
                List.of("NOODLE"), 1, List.of("SPICY"), 1)).willReturn(42L);
        assertThat(foodService.countSearchFoods(" 라멘 ", Set.of(" JP ", "JP", " "),
                Set.of(" NOODLE "), Set.of(" SPICY "))).isEqualTo(42);
    }

    @Test
    void countsEmptyConditionsWithSentinels() {
        given(foodRepository.countSearchFoods("", List.of("__NO_CUISINE_TYPE_FILTER__"), 0,
                List.of("__NO_CATEGORY_FILTER__"), 0, List.of("__NO_TAG_FILTER__"), 0)).willReturn(0L);
        assertThat(foodService.countSearchFoods(null, null, Set.of(), Set.of(" "))).isZero();
    }

    @Mock
    private FoodRepository foodRepository;

    @Mock
    private MukbangVideoRepository mukbangVideoRepository;

    @Mock
    private FoodSummaryMapper foodSummaryMapper;

    @Mock
    private FoodSearchPreferenceScoreProvider preferenceScoreProvider;

    @Mock
    private PersonalizedFoodRecommendationProperties personalizedProperties;

    @Mock
    private PersonalizedFoodRecommendationMetrics personalizedMetrics;

    @InjectMocks
    private FoodService foodService;

    @DisplayName("개인화 추천은 넓은 후보군을 한 번 평가해 점수순과 음식 ID순으로 반환한다")
    @Test
    void personalizedRecommendationsSortByScoreThenFoodId() {
        UUID memberId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        Food first = scoringFood(1L, "KR", "RICE", List.of("MILD"));
        Food second = scoringFood(2L, "JP", "NOODLE", List.of("SPICY"));
        Food third = scoringFood(3L, "CN", "NOODLE", List.of("SPICY"));
        FoodRecommendationSummary firstSummary = recommendationSummary(1L);
        FoodRecommendationSummary secondSummary = recommendationSummary(2L);
        given(personalizedProperties.enabled()).willReturn(true);
        given(personalizedProperties.candidatePoolMultiplier()).willReturn(5);
        given(foodRepository.countPersonalizedCandidates(
                any(), anyInt(), any(), anyInt()
        )).willReturn(3L);
        given(foodRepository.findPersonalizedCandidateIds(
                any(), anyInt(), any(), anyInt(), anyInt(), anyLong()
        )).willReturn(List.of(3L, 2L, 1L));
        given(foodRepository.findAllPersonalizedCandidatesByIdIn(
                List.of(3L, 2L, 1L)
        )).willReturn(List.of(first, third, second));
        given(preferenceScoreProvider.calculateScores(eq(memberId), any()))
                .willReturn(Map.of(
                        1L, new BigDecimal("6.0"),
                        2L, new BigDecimal("6.0")
                ));
        given(foodSummaryMapper.toRecommendationSummary(first)).willReturn(firstSummary);
        given(foodSummaryMapper.toRecommendationSummary(second)).willReturn(secondSummary);

        List<FoodRecommendationSummary> result = foodService
                .getPersonalizedRecommendedFoods(memberId, 2, null, Set.of());

        assertThat(result).containsExactly(firstSummary, secondSummary);
        verify(foodRepository).findPersonalizedCandidateIds(
                List.of("__NO_CUISINE_TYPE_FILTER__"),
                0,
                List.of("__NO_CATEGORY_FILTER__"),
                0,
                3,
                0
        );
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<FoodSearchPreferenceCandidate>> candidatesCaptor =
                ArgumentCaptor.forClass(List.class);
        verify(preferenceScoreProvider)
                .calculateScores(eq(memberId), candidatesCaptor.capture());
        assertThat(candidatesCaptor.getValue())
                .extracting(FoodSearchPreferenceCandidate::foodId)
                .containsExactly(3L, 2L, 1L);
    }

    @DisplayName("후보가 조회 범위보다 많으면 ID 정렬 결과의 무작위 구간만 읽는다")
    @Test
    void personalizedRecommendationsReadRandomIdWindow() {
        UUID memberId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        Food food = scoringFood(1L, "JP", "NOODLE", List.of("SPICY"));
        FoodRecommendationSummary summary = recommendationSummary(1L);
        given(personalizedProperties.enabled()).willReturn(true);
        given(personalizedProperties.candidatePoolMultiplier()).willReturn(5);
        given(foodRepository.countPersonalizedCandidates(
                any(), anyInt(), any(), anyInt()
        )).willReturn(100L);
        given(foodRepository.findPersonalizedCandidateIds(
                any(), anyInt(), any(), anyInt(), anyInt(), anyLong()
        )).willReturn(List.of(1L));
        given(foodRepository.findAllPersonalizedCandidatesByIdIn(List.of(1L)))
                .willReturn(List.of(food));
        given(preferenceScoreProvider.calculateScores(eq(memberId), any()))
                .willReturn(Map.of(1L, BigDecimal.ONE));
        given(foodSummaryMapper.toRecommendationSummary(food)).willReturn(summary);

        assertThat(foodService.getPersonalizedRecommendedFoods(
                memberId,
                1,
                Set.of("JP"),
                Set.of("NOODLE")
        )).containsExactly(summary);

        ArgumentCaptor<Long> offsetCaptor = ArgumentCaptor.forClass(Long.class);
        verify(foodRepository).findPersonalizedCandidateIds(
                eq(List.of("JP")),
                eq(1),
                eq(List.of("NOODLE")),
                eq(1),
                eq(5),
                offsetCaptor.capture()
        );
        assertThat(offsetCaptor.getValue()).isBetween(0L, 95L);
    }

    @DisplayName("개인화 추천 후보가 없으면 검색 선호도 점수를 조회하지 않는다")
    @Test
    void personalizedRecommendationsSkipScoringForEmptyCandidates() {
        UUID memberId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        given(personalizedProperties.enabled()).willReturn(true);
        given(personalizedProperties.candidatePoolMultiplier()).willReturn(5);
        given(foodRepository.countPersonalizedCandidates(
                any(), anyInt(), any(), anyInt()
        )).willReturn(0L);

        assertThat(foodService.getPersonalizedRecommendedFoods(
                memberId,
                2,
                null,
                null
        )).isEmpty();
        verify(preferenceScoreProvider, never()).calculateScores(any(), any());
    }

    @DisplayName("후보 개수 조회 후 ID 결과가 비면 엔티티와 점수를 조회하지 않는다")
    @Test
    void personalizedRecommendationsSkipScoringWhenCandidateIdsDisappear() {
        UUID memberId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        given(personalizedProperties.enabled()).willReturn(true);
        given(personalizedProperties.candidatePoolMultiplier()).willReturn(5);
        given(foodRepository.countPersonalizedCandidates(
                any(), anyInt(), any(), anyInt()
        )).willReturn(1L);
        given(foodRepository.findPersonalizedCandidateIds(
                any(), anyInt(), any(), anyInt(), anyInt(), anyLong()
        )).willReturn(List.of());

        assertThat(foodService.getPersonalizedRecommendedFoods(
                memberId,
                2,
                null,
                null
        )).isEmpty();
        verify(foodRepository, never()).findAllPersonalizedCandidatesByIdIn(any());
        verify(preferenceScoreProvider, never()).calculateScores(any(), any());
    }

    @DisplayName("ID 조회 후 삭제된 후보는 점수 계산 대상에서 제외한다")
    @Test
    void personalizedRecommendationsIgnoreMissingCandidateEntities() {
        UUID memberId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        Food food = scoringFood(1L, "JP", "NOODLE", List.of("SPICY"));
        FoodRecommendationSummary summary = recommendationSummary(1L);
        given(personalizedProperties.enabled()).willReturn(true);
        given(personalizedProperties.candidatePoolMultiplier()).willReturn(2);
        given(foodRepository.countPersonalizedCandidates(
                any(), anyInt(), any(), anyInt()
        )).willReturn(2L);
        given(foodRepository.findPersonalizedCandidateIds(
                any(), anyInt(), any(), anyInt(), anyInt(), anyLong()
        )).willReturn(List.of(1L, 2L));
        given(foodRepository.findAllPersonalizedCandidatesByIdIn(List.of(1L, 2L)))
                .willReturn(List.of(food));
        given(preferenceScoreProvider.calculateScores(eq(memberId), any()))
                .willReturn(Map.of(1L, BigDecimal.ONE));
        given(foodSummaryMapper.toRecommendationSummary(food)).willReturn(summary);

        assertThat(foodService.getPersonalizedRecommendedFoods(
                memberId,
                1,
                null,
                null
        )).containsExactly(summary);
    }

    @DisplayName("개인화 추천이 비활성화되면 기존 무작위 추천을 반환한다")
    @Test
    void personalizedRecommendationsUseRandomFallbackWhenDisabled() {
        UUID memberId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        Food food = mock(Food.class);
        FoodRecommendationSummary summary = recommendationSummary(1L);
        given(personalizedProperties.enabled()).willReturn(false);
        given(foodRepository.findRandomFoods(any(Pageable.class))).willReturn(List.of(food));
        given(foodSummaryMapper.toRecommendationSummary(food)).willReturn(summary);

        assertThat(foodService.getPersonalizedRecommendedFoods(
                memberId,
                1,
                null,
                null
        )).containsExactly(summary);
        verify(preferenceScoreProvider, never()).calculateScores(any(), any());
    }

    @DisplayName("점수 계산 실패 시 설정에 따라 기존 후보 순서로 대체한다")
    @Test
    void personalizedRecommendationsFallbackWhenScoringFails() {
        UUID memberId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        Food first = scoringFood(1L, "KR", "RICE", List.of("MILD"));
        Food second = scoringFood(2L, "JP", "NOODLE", List.of("SPICY"));
        FoodRecommendationSummary firstSummary = recommendationSummary(1L);
        given(personalizedProperties.enabled()).willReturn(true);
        given(personalizedProperties.fallbackEnabled()).willReturn(true);
        given(personalizedProperties.candidatePoolMultiplier()).willReturn(2);
        given(foodRepository.countPersonalizedCandidates(
                any(), anyInt(), any(), anyInt()
        )).willReturn(2L);
        given(foodRepository.findPersonalizedCandidateIds(
                any(), anyInt(), any(), anyInt(), anyInt(), anyLong()
        )).willReturn(List.of(1L, 2L));
        given(foodRepository.findAllPersonalizedCandidatesByIdIn(List.of(1L, 2L)))
                .willReturn(List.of(first, second));
        given(preferenceScoreProvider.calculateScores(eq(memberId), any()))
                .willThrow(new IllegalStateException("preference unavailable"));
        given(foodSummaryMapper.toRecommendationSummary(first)).willReturn(firstSummary);

        assertThat(foodService.getPersonalizedRecommendedFoods(
                memberId,
                1,
                null,
                null
        )).containsExactly(firstSummary);
    }

    @DisplayName("fallback이 비활성화되면 점수 계산 예외를 전파한다")
    @Test
    void personalizedRecommendationsPropagateFailureWhenFallbackDisabled() {
        UUID memberId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        Food food = scoringFood(1L, "KR", "RICE", List.of("MILD"));
        given(personalizedProperties.enabled()).willReturn(true);
        given(personalizedProperties.fallbackEnabled()).willReturn(false);
        given(personalizedProperties.candidatePoolMultiplier()).willReturn(1);
        given(foodRepository.countPersonalizedCandidates(
                any(), anyInt(), any(), anyInt()
        )).willReturn(1L);
        given(foodRepository.findPersonalizedCandidateIds(
                any(), anyInt(), any(), anyInt(), anyInt(), anyLong()
        )).willReturn(List.of(1L));
        given(foodRepository.findAllPersonalizedCandidatesByIdIn(List.of(1L)))
                .willReturn(List.of(food));
        given(preferenceScoreProvider.calculateScores(eq(memberId), any()))
                .willThrow(new IllegalStateException("preference unavailable"));

        assertThatThrownBy(() -> foodService.getPersonalizedRecommendedFoods(
                memberId,
                1,
                null,
                null
        ))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("preference unavailable");
    }

    @DisplayName("추천 필터가 없으면 기본 랜덤 음식 조회 결과를 추천 요약으로 반환한다")
    @Test
    void getRecommendedFoodsWithoutFiltersUsesDefaultRandomSearch() {
        Food food = mock(Food.class);
        FoodRecommendationSummary summary = recommendationSummary(1L);
        given(foodRepository.findRandomFoods(any(Pageable.class))).willReturn(List.of(food));
        given(foodSummaryMapper.toRecommendationSummary(food)).willReturn(summary);

        List<FoodRecommendationSummary> result = foodService.getRecommendedFoods(5, null, Set.of());

        assertThat(result).containsExactly(summary);
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(foodRepository).findRandomFoods(pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(5);
    }

    @DisplayName("요리 유형과 카테고리 필터가 모두 있으면 조합 조건으로 추천 음식을 조회한다")
    @Test
    void getRecommendedFoodsWithCuisineTypeAndCategoryFiltersUsesCombinedSearch() {
        Food food = mock(Food.class);
        FoodRecommendationSummary summary = recommendationSummary(2L);
        Set<String> cuisineTypeCodes = Set.of("KR");
        Set<String> categoryCodes = Set.of("SOUP");
        given(foodRepository.findRandomFoodsByCuisineTypeInAndCategoryIn(
                eq(cuisineTypeCodes),
                eq(categoryCodes),
                any(Pageable.class)
        )).willReturn(List.of(food));
        given(foodSummaryMapper.toRecommendationSummary(food)).willReturn(summary);

        List<FoodRecommendationSummary> result = foodService.getRecommendedFoods(3, cuisineTypeCodes, categoryCodes);

        assertThat(result).containsExactly(summary);
        verify(foodRepository).findRandomFoodsByCuisineTypeInAndCategoryIn(
                eq(cuisineTypeCodes),
                eq(categoryCodes),
                any(Pageable.class)
        );
    }

    @DisplayName("요리 유형 필터만 있으면 요리 유형 조건으로 추천 음식을 조회한다")
    @Test
    void getRecommendedFoodsWithCuisineTypeFilterUsesCuisineTypeSearch() {
        Food food = mock(Food.class);
        FoodRecommendationSummary summary = recommendationSummary(4L);
        Set<String> cuisineTypeCodes = Set.of("KR", "JP");
        given(foodRepository.findRandomFoodsByCuisineTypeIn(
                eq(cuisineTypeCodes),
                any(Pageable.class)
        )).willReturn(List.of(food));
        given(foodSummaryMapper.toRecommendationSummary(food)).willReturn(summary);

        List<FoodRecommendationSummary> result = foodService.getRecommendedFoods(4, cuisineTypeCodes, Set.of());

        assertThat(result).containsExactly(summary);
        verify(foodRepository).findRandomFoodsByCuisineTypeIn(
                eq(cuisineTypeCodes),
                any(Pageable.class)
        );
    }

    @DisplayName("카테고리 필터가 null이고 요리 유형 필터만 있으면 요리 유형 조건으로 추천 음식을 조회한다")
    @Test
    void getRecommendedFoodsWithCuisineTypeFilterAndNullCategoryUsesCuisineTypeSearch() {
        Food food = mock(Food.class);
        FoodRecommendationSummary summary = recommendationSummary(7L);
        Set<String> cuisineTypeCodes = Set.of("KR");
        given(foodRepository.findRandomFoodsByCuisineTypeIn(
                eq(cuisineTypeCodes),
                any(Pageable.class)
        )).willReturn(List.of(food));
        given(foodSummaryMapper.toRecommendationSummary(food)).willReturn(summary);

        List<FoodRecommendationSummary> result = foodService.getRecommendedFoods(2, cuisineTypeCodes, null);

        assertThat(result).containsExactly(summary);
        verify(foodRepository).findRandomFoodsByCuisineTypeIn(
                eq(cuisineTypeCodes),
                any(Pageable.class)
        );
    }

    @DisplayName("카테고리 필터만 있으면 카테고리 조건으로 추천 음식을 조회한다")
    @Test
    void getRecommendedFoodsWithCategoryFilterUsesCategorySearch() {
        Food food = mock(Food.class);
        FoodRecommendationSummary summary = recommendationSummary(5L);
        Set<String> categoryCodes = Set.of("SOUP", "RICE");
        given(foodRepository.findRandomFoodsByCategoryIn(
                eq(categoryCodes),
                any(Pageable.class)
        )).willReturn(List.of(food));
        given(foodSummaryMapper.toRecommendationSummary(food)).willReturn(summary);

        List<FoodRecommendationSummary> result = foodService.getRecommendedFoods(4, Set.of(), categoryCodes);

        assertThat(result).containsExactly(summary);
        verify(foodRepository).findRandomFoodsByCategoryIn(
                eq(categoryCodes),
                any(Pageable.class)
        );
    }

    @DisplayName("음식 검색은 검색어와 코드 필터를 정규화해서 repository에 전달한다")
    @Test
    void searchFoodsNormalizesQueryAndCodes() {
        Food food = mock(Food.class);
        FoodRecommendationSummary summary = recommendationSummary(3L);
        given(foodRepository.searchFoods(
                eq("ramen"),
                any(),
                eq(2),
                any(),
                eq(0),
                any(),
                eq(2),
                any(Pageable.class)
        )).willReturn(List.of(food));
        given(foodSummaryMapper.toRecommendationSummary(food)).willReturn(summary);

        List<FoodRecommendationSummary> result = foodService.searchFoods(
                " ramen ",
                new LinkedHashSet<>(List.of(" KR ", "", "JP")),
                Set.of(),
                new LinkedHashSet<>(List.of(" SPICY ", "HOT", "SPICY"))
        );

        assertThat(result).containsExactly(summary);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> cuisineTypeCodesCaptor = ArgumentCaptor.forClass(List.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> categoryCodesCaptor = ArgumentCaptor.forClass(List.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> tagCodesCaptor = ArgumentCaptor.forClass(List.class);
        verify(foodRepository).searchFoods(
                eq("ramen"),
                cuisineTypeCodesCaptor.capture(),
                eq(2),
                categoryCodesCaptor.capture(),
                eq(0),
                tagCodesCaptor.capture(),
                eq(2),
                any(Pageable.class)
        );
        assertThat(cuisineTypeCodesCaptor.getValue()).containsExactly("KR", "JP");
        assertThat(categoryCodesCaptor.getValue()).containsExactly("__NO_CATEGORY_FILTER__");
        assertThat(tagCodesCaptor.getValue()).containsExactly("SPICY", "HOT");
    }

    @DisplayName("음식 검색 조건이 없으면 sentinel 필터 값을 repository에 전달한다")
    @Test
    void searchFoodsUsesSentinelValuesWhenConditionsAreEmpty() {
        Food food = mock(Food.class);
        FoodRecommendationSummary summary = recommendationSummary(6L);
        given(foodRepository.searchFoods(
                eq(""),
                any(),
                eq(0),
                any(),
                eq(0),
                any(),
                eq(0),
                any(Pageable.class)
        )).willReturn(List.of(food));
        given(foodSummaryMapper.toRecommendationSummary(food)).willReturn(summary);

        List<FoodRecommendationSummary> result = foodService.searchFoods(null, null, null, null);

        assertThat(result).containsExactly(summary);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> cuisineTypeCodesCaptor = ArgumentCaptor.forClass(List.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> categoryCodesCaptor = ArgumentCaptor.forClass(List.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> tagCodesCaptor = ArgumentCaptor.forClass(List.class);
        verify(foodRepository).searchFoods(
                eq(""),
                cuisineTypeCodesCaptor.capture(),
                eq(0),
                categoryCodesCaptor.capture(),
                eq(0),
                tagCodesCaptor.capture(),
                eq(0),
                any(Pageable.class)
        );
        assertThat(cuisineTypeCodesCaptor.getValue()).containsExactly("__NO_CUISINE_TYPE_FILTER__");
        assertThat(categoryCodesCaptor.getValue()).containsExactly("__NO_CATEGORY_FILTER__");
        assertThat(tagCodesCaptor.getValue()).containsExactly("__NO_TAG_FILTER__");
    }

    @DisplayName("음식 검색은 카테고리 코드 필터를 정규화해서 repository에 전달한다")
    @Test
    void searchFoodsNormalizesCategoryCodes() {
        Food food = mock(Food.class);
        FoodRecommendationSummary summary = recommendationSummary(8L);
        given(foodRepository.searchFoods(
                eq(""),
                any(),
                eq(0),
                any(),
                eq(2),
                any(),
                eq(0),
                any(Pageable.class)
        )).willReturn(List.of(food));
        given(foodSummaryMapper.toRecommendationSummary(food)).willReturn(summary);

        List<FoodRecommendationSummary> result = foodService.searchFoods(
                " ",
                Set.of(),
                new LinkedHashSet<>(List.of(" SOUP ", "RICE", "SOUP")),
                Set.of()
        );

        assertThat(result).containsExactly(summary);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> categoryCodesCaptor = ArgumentCaptor.forClass(List.class);
        verify(foodRepository).searchFoods(
                eq(""),
                any(),
                eq(0),
                categoryCodesCaptor.capture(),
                eq(2),
                any(),
                eq(0),
                any(Pageable.class)
        );
        assertThat(categoryCodesCaptor.getValue()).containsExactly("SOUP", "RICE");
    }

    @DisplayName("음식 ID 목록이 비어 있으면 repository를 호출하지 않고 빈 목록을 반환한다")
    @Test
    void findFoodsByIdsReturnsEmptyListWithoutRepositoryCallWhenIdsAreEmpty() {
        List<FoodSummary> result = foodService.findFoodsByIds(List.of());

        assertThat(result).isEmpty();
        verify(foodRepository, never()).findAllByIdIn(any());
    }

    @DisplayName("음식 ID 목록으로 조회한 결과를 음식 요약으로 반환한다")
    @Test
    void findFoodsByIdsReturnsFoodSummaries() {
        Food food = mock(Food.class);
        FoodSummary summary = foodSummary(1L);
        given(foodRepository.findAllByIdIn(List.of(1L, 2L))).willReturn(List.of(food));
        given(foodSummaryMapper.toSummary(food)).willReturn(summary);

        List<FoodSummary> result = foodService.findFoodsByIds(List.of(1L, 2L),
                com.recommendfood.common.localization.ContentLanguage.KOREAN);

        assertThat(result).containsExactly(summary);
    }

    @DisplayName("음식 상세 조회 대상이 있으면 음식 요약을 반환한다")
    @Test
    void getFoodReturnsFoodSummary() {
        Food food = mock(Food.class);
        FoodSummary summary = foodSummary(1L);
        given(foodRepository.findById(1L)).willReturn(Optional.of(food));
        given(foodSummaryMapper.toSummary(food)).willReturn(summary);

        FoodSummary result = foodService.getFood(1L);

        assertThat(result).isSameAs(summary);
    }

    @DisplayName("음식 상세 조회 대상이 없으면 예외를 던진다")
    @Test
    void getFoodThrowsExceptionWhenFoodDoesNotExist() {
        given(foodRepository.findById(1L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> foodService.getFood(1L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("음식 정보를 찾을 수 없습니다.");
        assertThatThrownBy(() -> foodService.getFood(1L, com.recommendfood.common.localization.ContentLanguage.JAPANESE))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("음식 정보를 찾을 수 없습니다.");
    }

    @DisplayName("일본어 상세 조회는 언어가 없으면 DB 조회 전에 거부한다")
    @Test
    void japaneseDetailRejectsMissingLanguageBeforeQuerying() {
        assertThatThrownBy(() -> foodService.getFood(1L, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("표시 언어가 지정되어있지 않습니다.");
        verifyNoInteractions(foodRepository, foodSummaryMapper);
    }

    @DisplayName("일본어 전용 상세 조회는 한국어 요청을 DB 조회 전에 거부한다")
    @Test
    void japaneseDetailRejectsKoreanBeforeQuerying() {
        assertThatThrownBy(() -> foodService.getFood(1L, ContentLanguage.KOREAN))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("지원하지 않는 언어입니다. language=KOREAN");
        verifyNoInteractions(foodRepository, foodSummaryMapper);
    }

    @DisplayName("먹방 영상 정렬값이 유효하지 않으면 최신순 정렬을 사용한다")
    @Test
    void getMukbangVideosUsesLatestSortWhenSortIsInvalid() {
        MukbangVideo video = mock(MukbangVideo.class);
        MukbangVideoSummary summary = new MukbangVideoSummary(
                "title",
                "creator",
                "오늘",
                "1",
                "2",
                "thumbnail",
                "url"
        );
        given(mukbangVideoRepository.findPublishableByFoodId(eq(1L), any(), any(Pageable.class)))
                .willReturn(List.of(video));
        given(foodSummaryMapper.toMukbangVideoSummary(video)).willReturn(summary);

        List<MukbangVideoSummary> result = foodService.getMukbangVideos(1L, "unknown", 2, 20,
                com.recommendfood.common.localization.ContentLanguage.KOREAN);

        assertThat(result).containsExactly(summary);
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(mukbangVideoRepository).findPublishableByFoodId(eq(1L), any(), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getPageNumber()).isEqualTo(2);
        assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(20);
        assertThat(pageableCaptor.getValue().getSort().getOrderFor("uploadedAt").isDescending()).isTrue();
    }

    @Test
    void japaneseVideoPageKeepsPublicationQuerySortAndPagination() {
        var video = mock(MukbangVideo.class);
        var summary = new MukbangVideoSummary("한국 제목", "채널", "1日前", "1万", "2万", "thumb", "url");
        given(mukbangVideoRepository.findPublishableByFoodId(eq(1L), any(), any(Pageable.class)))
                .willReturn(List.of(video));
        given(foodSummaryMapper.toMukbangVideoSummary(video, ContentLanguage.JAPANESE)).willReturn(summary);

        assertThat(foodService.getMukbangVideos(1L, "views", 2, 20, ContentLanguage.JAPANESE))
                .containsExactly(summary);

        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(mukbangVideoRepository).findPublishableByFoodId(eq(1L), any(), page.capture());
        assertThat(page.getValue().getPageNumber()).isEqualTo(2);
        assertThat(page.getValue().getPageSize()).isEqualTo(20);
        assertThat(page.getValue().getSort().getOrderFor("views").isDescending()).isTrue();
    }

    @DisplayName("먹방 영상 정렬값이 비어 있으면 최신순 정렬을 사용한다")
    @Test
    void getMukbangVideosUsesLatestSortWhenSortIsBlank() {
        given(mukbangVideoRepository.findPublishableByFoodId(eq(1L), any(), any(Pageable.class)))
                .willReturn(List.of());

        List<MukbangVideoSummary> result = foodService.getMukbangVideos(1L, " ", 0, 10);

        assertThat(result).isEmpty();
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(mukbangVideoRepository).findPublishableByFoodId(eq(1L), any(), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getSort().getOrderFor("uploadedAt").isDescending()).isTrue();
    }

    @DisplayName("먹방 영상 정렬값이 null이면 최신순 정렬을 사용한다")
    @Test
    void getMukbangVideosUsesLatestSortWhenSortIsNull() {
        given(mukbangVideoRepository.findPublishableByFoodId(eq(1L), any(), any(Pageable.class)))
                .willReturn(List.of());

        List<MukbangVideoSummary> result = foodService.getMukbangVideos(1L, null, 0, 10);

        assertThat(result).isEmpty();
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(mukbangVideoRepository).findPublishableByFoodId(eq(1L), any(), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getSort().getOrderFor("uploadedAt").isDescending()).isTrue();
    }

    @DisplayName("먹방 영상 정렬값이 likes이면 좋아요 내림차순 정렬을 사용한다")
    @Test
    void getMukbangVideosUsesLikesSort() {
        given(mukbangVideoRepository.findPublishableByFoodId(eq(1L), any(), any(Pageable.class)))
                .willReturn(List.of());

        List<MukbangVideoSummary> result = foodService.getMukbangVideos(1L, "likes", 0, 10);

        assertThat(result).isEmpty();
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(mukbangVideoRepository).findPublishableByFoodId(eq(1L), any(), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getSort().getOrderFor("likes").isDescending()).isTrue();
    }

    @DisplayName("먹방 영상 정렬값이 views이면 조회수 내림차순 정렬을 사용한다")
    @Test
    void getMukbangVideosUsesViewsSort() {
        given(mukbangVideoRepository.findPublishableByFoodId(eq(1L), any(), any(Pageable.class)))
                .willReturn(List.of());

        List<MukbangVideoSummary> result = foodService.getMukbangVideos(1L, "views", 0, 10);

        assertThat(result).isEmpty();
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(mukbangVideoRepository).findPublishableByFoodId(eq(1L), any(), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getSort().getOrderFor("views").isDescending()).isTrue();
    }

    private FoodRecommendationSummary recommendationSummary(long id) {
        return new FoodRecommendationSummary(
                id,
                "한식",
                "찌개",
                "김치찌개",
                "매콤한 찌개",
                "/assets/images/foods/kimchi-jjigae.png"
        );
    }

    private Food scoringFood(
            long id,
            String cuisineType,
            String category,
            List<String> tags
    ) {
        Food food = mock(Food.class);
        given(food.getId()).willReturn(id);
        given(food.getCuisineType()).willReturn(cuisineType);
        given(food.getCategory()).willReturn(category);
        given(food.getTags()).willReturn(tags);
        return food;
    }

    private FoodSummary foodSummary(long id) {
        return new FoodSummary(
                id,
                "한식",
                "찌개",
                "김치찌개",
                "매콤한 찌개",
                "김치와 돼지고기를 넣고 끓인 찌개",
                "/assets/images/foods/kimchi-jjigae.png",
                List.of("매운맛"),
                List.of(),
                null
        );
    }
}
