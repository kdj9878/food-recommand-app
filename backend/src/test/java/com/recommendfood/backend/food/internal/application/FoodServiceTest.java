package com.recommendfood.backend.food.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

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
import com.recommendfood.common.domain.Food;
import com.recommendfood.common.domain.MukbangVideo;

@ExtendWith(MockitoExtension.class)
class FoodServiceTest {

    @Mock
    private FoodRepository foodRepository;

    @Mock
    private MukbangVideoRepository mukbangVideoRepository;

    @Mock
    private FoodSummaryMapper foodSummaryMapper;

    @InjectMocks
    private FoodService foodService;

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

        List<FoodSummary> result = foodService.findFoodsByIds(List.of(1L, 2L));

        assertThat(result).containsExactly(summary);
    }

    @DisplayName("정규화된 음식명과 정확히 일치하는 음식 ID를 한 번에 반환한다")
    @Test
    void findsFoodIdsByExactNormalizedNames() {
        Food ramen = mock(Food.class);
        Food pasta = mock(Food.class);
        given(ramen.getName()).willReturn("라멘");
        given(ramen.getId()).willReturn(2L);
        given(pasta.getName()).willReturn("PASTA");
        given(pasta.getId()).willReturn(3L);
        given(foodRepository.findAllByNormalizedNameIn(Set.of("라멘", "pasta")))
                .willReturn(List.of(ramen, pasta));

        Map<String, Long> result = foodService.findFoodIdsByExactNames(
                List.of(" 라멘 ", "PASTA", "pasta")
        );

        assertThat(result).containsExactlyInAnyOrderEntriesOf(Map.of(
                "라멘", 2L,
                "pasta", 3L
        ));
    }

    @DisplayName("유효한 음식명이 없으면 음식 저장소에 접근하지 않는다")
    @Test
    void skipsExactNameLookupWhenNamesAreEmpty() {
        Map<String, Long> result = foodService.findFoodIdsByExactNames(
                java.util.Arrays.asList(null, " ")
        );

        assertThat(result).isEmpty();
        verify(foodRepository, never()).findAllByNormalizedNameIn(any());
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
        given(mukbangVideoRepository.findByFood_Id(eq(1L), any(Pageable.class)))
                .willReturn(List.of(video));
        given(foodSummaryMapper.toMukbangVideoSummary(video)).willReturn(summary);

        List<MukbangVideoSummary> result = foodService.getMukbangVideos(1L, "unknown", 2, 20);

        assertThat(result).containsExactly(summary);
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(mukbangVideoRepository).findByFood_Id(eq(1L), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getPageNumber()).isEqualTo(2);
        assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(20);
        assertThat(pageableCaptor.getValue().getSort().getOrderFor("uploadedAt").isDescending()).isTrue();
    }

    @DisplayName("먹방 영상 정렬값이 비어 있으면 최신순 정렬을 사용한다")
    @Test
    void getMukbangVideosUsesLatestSortWhenSortIsBlank() {
        given(mukbangVideoRepository.findByFood_Id(eq(1L), any(Pageable.class)))
                .willReturn(List.of());

        List<MukbangVideoSummary> result = foodService.getMukbangVideos(1L, " ", 0, 10);

        assertThat(result).isEmpty();
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(mukbangVideoRepository).findByFood_Id(eq(1L), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getSort().getOrderFor("uploadedAt").isDescending()).isTrue();
    }

    @DisplayName("먹방 영상 정렬값이 null이면 최신순 정렬을 사용한다")
    @Test
    void getMukbangVideosUsesLatestSortWhenSortIsNull() {
        given(mukbangVideoRepository.findByFood_Id(eq(1L), any(Pageable.class)))
                .willReturn(List.of());

        List<MukbangVideoSummary> result = foodService.getMukbangVideos(1L, null, 0, 10);

        assertThat(result).isEmpty();
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(mukbangVideoRepository).findByFood_Id(eq(1L), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getSort().getOrderFor("uploadedAt").isDescending()).isTrue();
    }

    @DisplayName("먹방 영상 정렬값이 likes이면 좋아요 내림차순 정렬을 사용한다")
    @Test
    void getMukbangVideosUsesLikesSort() {
        given(mukbangVideoRepository.findByFood_Id(eq(1L), any(Pageable.class)))
                .willReturn(List.of());

        List<MukbangVideoSummary> result = foodService.getMukbangVideos(1L, "likes", 0, 10);

        assertThat(result).isEmpty();
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(mukbangVideoRepository).findByFood_Id(eq(1L), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getSort().getOrderFor("likes").isDescending()).isTrue();
    }

    @DisplayName("먹방 영상 정렬값이 views이면 조회수 내림차순 정렬을 사용한다")
    @Test
    void getMukbangVideosUsesViewsSort() {
        given(mukbangVideoRepository.findByFood_Id(eq(1L), any(Pageable.class)))
                .willReturn(List.of());

        List<MukbangVideoSummary> result = foodService.getMukbangVideos(1L, "views", 0, 10);

        assertThat(result).isEmpty();
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(mukbangVideoRepository).findByFood_Id(eq(1L), pageableCaptor.capture());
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
