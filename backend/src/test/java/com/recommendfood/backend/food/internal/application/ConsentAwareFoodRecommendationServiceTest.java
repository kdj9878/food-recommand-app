package com.recommendfood.backend.food.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.recommendfood.backend.food.internal.records.FoodRecommendationResult;
import com.recommendfood.backend.food.internal.records.FoodRecommendationSummary;
import com.recommendfood.backend.food.internal.records.FoodRecommendationType;
import com.recommendfood.backend.member.HistoryUsageConsentReader;

@ExtendWith(MockitoExtension.class)
class ConsentAwareFoodRecommendationServiceTest {

    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final FoodRecommendationSummary FOOD = new FoodRecommendationSummary(
            1L,
            "KR",
            "SOUP",
            "김치찌개",
            "매콤한 찌개",
            "/assets/images/foods/kimchi-stew.png"
    );

    @Mock
    private FoodService foodService;

    @Mock
    private HistoryUsageConsentReader consentReader;

    @Mock
    private PersonalizedFoodRecommendationMetrics recommendationMetrics;

    private ConsentAwareFoodRecommendationService recommendationService;

    @BeforeEach
    void setUp() {
        recommendationService = new ConsentAwareFoodRecommendationService(
                foodService,
                consentReader,
                recommendationMetrics
        );
    }

    @Test
    void excludesRecentFoodsBeforeLimitingCommonResults() {
        FoodRecommendationSummary second = new FoodRecommendationSummary(
                2L, "KR", "SOUP", "된장찌개", "찌개", "/images/2.webp"
        );
        FoodRecommendationSummary third = new FoodRecommendationSummary(
                3L, "KR", "SOUP", "순두부찌개", "찌개", "/images/3.webp"
        );
        given(foodService.getRecommendedFoods(2, null, null))
                .willReturn(List.of(FOOD, second, third));

        FoodRecommendationResult result = recommendationService.recommendExcluding(
                null, 1, null, null, Set.of(1L)
        );

        assertThat(result.recommendations()).containsExactly(second);
        assertThat(result.type()).isEqualTo(FoodRecommendationType.COMMON_UNAUTHENTICATED);
    }

    @Test
    void excludesPersonalizedResultsAndKeepsRecommendationType() {
        given(consentReader.hasConsent(MEMBER_ID)).willReturn(true);
        given(foodService.getPersonalizedRecommendedFoods(MEMBER_ID, 3, null, null))
                .willReturn(List.of(FOOD));

        FoodRecommendationResult result = recommendationService.recommendExcluding(
                MEMBER_ID, 2, null, null, Set.of(1L)
        );

        assertThat(result.recommendations()).isEmpty();
        assertThat(result.type()).isEqualTo(FoodRecommendationType.PERSONALIZED);
    }

    @Test
    void missingExclusionsUseExistingCandidateCountForNonConsentingMember() {
        given(consentReader.hasConsent(MEMBER_ID)).willReturn(false);
        given(foodService.getRecommendedFoods(2, null, null)).willReturn(List.of(FOOD));
        assertThat(recommendationService.recommendExcluding(
                MEMBER_ID, 2, null, null, null
        ).recommendations()).containsExactly(FOOD);
        assertThat(recommendationService.recommendExcluding(
                MEMBER_ID, 2, null, null, Set.of()
        ).recommendations()).containsExactly(FOOD);
    }

    @DisplayName("미인증 요청은 동의와 선호도를 조회하지 않고 공통 추천을 제공한다")
    @Test
    void recommendReturnsCommonRecommendationForUnauthenticatedRequest() {
        given(foodService.getRecommendedFoods(2, Set.of("KR"), Set.of("SOUP")))
                .willReturn(List.of(FOOD));

        FoodRecommendationResult result = recommendationService.recommend(
                null,
                2,
                Set.of("KR"),
                Set.of("SOUP")
        );

        assertThat(result.type()).isEqualTo(FoodRecommendationType.COMMON_UNAUTHENTICATED);
        assertThat(result.recommendations()).containsExactly(FOOD);
        verify(recommendationMetrics).recordCommonUnauthenticated();
        verify(consentReader, never()).hasConsent(org.mockito.ArgumentMatchers.any());
        verify(foodService, never()).getPersonalizedRecommendedFoods(
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any()
        );
    }

    @DisplayName("미동의 회원은 개인화 점수 저장소에 접근하지 않고 공통 추천을 제공한다")
    @Test
    void recommendReturnsCommonRecommendationForMemberWithoutConsent() {
        given(consentReader.hasConsent(MEMBER_ID)).willReturn(false);
        given(foodService.getRecommendedFoods(2, null, null)).willReturn(List.of(FOOD));

        FoodRecommendationResult result =
                recommendationService.recommend(MEMBER_ID, 2, null, null);

        assertThat(result.type()).isEqualTo(FoodRecommendationType.COMMON_NO_CONSENT);
        assertThat(result.recommendations()).containsExactly(FOOD);
        verify(recommendationMetrics).recordCommonNoConsent();
        verify(foodService, never()).getPersonalizedRecommendedFoods(
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any()
        );
    }

    @DisplayName("현재 정책에 동의한 회원만 개인화 추천을 조회한다")
    @Test
    void recommendReturnsPersonalizedRecommendationForConsentedMember() {
        given(consentReader.hasConsent(MEMBER_ID)).willReturn(true);
        given(foodService.getPersonalizedRecommendedFoods(
                MEMBER_ID,
                2,
                Set.of("KR"),
                Set.of("SOUP")
        )).willReturn(List.of(FOOD));

        FoodRecommendationResult result = recommendationService.recommend(
                MEMBER_ID,
                2,
                Set.of("KR"),
                Set.of("SOUP")
        );

        assertThat(result.type()).isEqualTo(FoodRecommendationType.PERSONALIZED);
        assertThat(result.recommendations()).containsExactly(FOOD);
        verify(foodService).getPersonalizedRecommendedFoods(
                MEMBER_ID,
                2,
                Set.of("KR"),
                Set.of("SOUP")
        );
        verify(foodService, never()).getRecommendedFoods(
                org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any()
        );
    }

    @DisplayName("동의 전 공통 추천에서 동의 후 개인화 추천으로 전환하고 철회 즉시 공통 추천으로 복귀한다")
    @Test
    void switchesRecommendationPathAcrossConsentLifecycle() {
        given(consentReader.hasConsent(MEMBER_ID)).willReturn(false, true, false);
        given(foodService.getRecommendedFoods(2, null, null)).willReturn(List.of(FOOD));
        given(foodService.getPersonalizedRecommendedFoods(MEMBER_ID, 2, null, null))
                .willReturn(List.of(FOOD));

        FoodRecommendationResult beforeConsent =
                recommendationService.recommend(MEMBER_ID, 2, null, null);
        FoodRecommendationResult afterConsent =
                recommendationService.recommend(MEMBER_ID, 2, null, null);
        FoodRecommendationResult afterWithdrawal =
                recommendationService.recommend(MEMBER_ID, 2, null, null);

        assertThat(beforeConsent.type())
                .isEqualTo(FoodRecommendationType.COMMON_NO_CONSENT);
        assertThat(afterConsent.type())
                .isEqualTo(FoodRecommendationType.PERSONALIZED);
        assertThat(afterWithdrawal.type())
                .isEqualTo(FoodRecommendationType.COMMON_NO_CONSENT);
        verify(foodService, times(2)).getRecommendedFoods(2, null, null);
        verify(foodService).getPersonalizedRecommendedFoods(MEMBER_ID, 2, null, null);
        verify(recommendationMetrics, times(2)).recordCommonNoConsent();
    }

    @DisplayName("철회 후에는 Redis에 이전 선호도가 남아 있어도 개인화 경로에 다시 접근하지 않는다")
    @Test
    void bypassesPersonalizedCacheAfterWithdrawal() {
        given(consentReader.hasConsent(MEMBER_ID)).willReturn(true, false);
        given(foodService.getPersonalizedRecommendedFoods(MEMBER_ID, 2, null, null))
                .willReturn(List.of(FOOD));
        given(foodService.getRecommendedFoods(2, null, null)).willReturn(List.of(FOOD));

        FoodRecommendationResult consented =
                recommendationService.recommend(MEMBER_ID, 2, null, null);
        FoodRecommendationResult withdrawn =
                recommendationService.recommend(MEMBER_ID, 2, null, null);

        assertThat(consented.type()).isEqualTo(FoodRecommendationType.PERSONALIZED);
        assertThat(withdrawn.type()).isEqualTo(FoodRecommendationType.COMMON_NO_CONSENT);
        verify(foodService).getPersonalizedRecommendedFoods(MEMBER_ID, 2, null, null);
        verify(foodService).getRecommendedFoods(2, null, null);
    }
}
