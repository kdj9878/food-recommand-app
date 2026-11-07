package com.recommendfood.backend.food.internal.application;

import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.recommendfood.backend.food.internal.records.FoodRecommendationResult;
import com.recommendfood.backend.food.internal.records.FoodRecommendationType;
import com.recommendfood.backend.member.HistoryUsageConsentReader;

/**
 * 인증과 이력 활용 동의에 따라 공통 또는 개인화 추천을 선택하는 서비스
 */
@Service
public class ConsentAwareFoodRecommendationService {

    /** 공통·개인화 음식 추천 서비스 */
    private final FoodService foodService;

    /** 회원의 현재 정책에 대한 이력 활용 동의 조회 계약 */
    private final HistoryUsageConsentReader consentReader;

    /** 추천 유형별 운영 지표 기록기 */
    private final PersonalizedFoodRecommendationMetrics recommendationMetrics;

    /**
     * 추천 분기에 필요한 의존성을 초기화한다.
     *
     * @param foodService 공통·개인화 음식 추천 서비스
     * @param consentReader 이력 활용 동의 조회 계약
     * @param recommendationMetrics 추천 유형별 운영 지표 기록기
     */
    public ConsentAwareFoodRecommendationService(
            FoodService foodService,
            HistoryUsageConsentReader consentReader,
            PersonalizedFoodRecommendationMetrics recommendationMetrics
    ) {
        this.foodService = foodService;
        this.consentReader = consentReader;
        this.recommendationMetrics = recommendationMetrics;
    }

    /**
     * 회원 인증과 현재 정책 동의 여부에 맞는 추천 목록을 조회한다.
     *
     * <p>회원 ID가 없거나 이력 활용에 동의하지 않은 경우 개인화 추천 서비스를
     * 호출하지 않아 검색 선호도 DB와 Redis에 접근하지 않는다.</p>
     *
     * @param memberId 인증 회원 ID. 미인증 요청이면 {@code null}
     * @param limit 반환할 추천 음식의 최대 개수
     * @param cuisineTypeCodes 추천 대상 요리 유형 코드
     * @param categoryCodes 추천 대상 카테고리 코드
     * @return 적용한 추천 유형과 음식 목록
     */
    public FoodRecommendationResult recommend(
            UUID memberId,
            int limit,
            Set<String> cuisineTypeCodes,
            Set<String> categoryCodes
    ) {
        if (memberId == null) {
            recommendationMetrics.recordCommonUnauthenticated();
            return commonRecommendation(
                    FoodRecommendationType.COMMON_UNAUTHENTICATED,
                    limit,
                    cuisineTypeCodes,
                    categoryCodes
            );
        }
        if (!consentReader.hasConsent(memberId)) {
            recommendationMetrics.recordCommonNoConsent();
            return commonRecommendation(
                    FoodRecommendationType.COMMON_NO_CONSENT,
                    limit,
                    cuisineTypeCodes,
                    categoryCodes
            );
        }
        return new FoodRecommendationResult(
                FoodRecommendationType.PERSONALIZED,
                foodService.getPersonalizedRecommendedFoods(
                        memberId,
                        limit,
                        cuisineTypeCodes,
                        categoryCodes
                )
        );
    }

    /**
     * 최근 목록의 음식을 제외한 추천 결과를 조회한다.
     *
     * <p>제외 개수만큼 후보를 추가 조회해 최종 목록을 제한하기 전에 제외한다.
     * 후보가 부족하면 더 짧은 목록을 반환하며 제외된 음식을 다시 채우지 않는다.</p>
     *
     * @param memberId 인증 회원 ID 또는 {@code null}
     * @param limit 최종 추천 최대 개수
     * @param cuisineTypeCodes 추천 대상 요리 유형 코드
     * @param categoryCodes 추천 대상 카테고리 코드
     * @param excludedFoodIds 제외할 음식 ID 집합, 최대 30개
     * @return 제외 조건과 기존 인증·동의 정책을 적용한 결과
     */
    public FoodRecommendationResult recommendExcluding(
            UUID memberId,
            int limit,
            Set<String> cuisineTypeCodes,
            Set<String> categoryCodes,
            Set<Long> excludedFoodIds
    ) {
        Set<Long> excluded = excludedFoodIds == null ? Set.of() : excludedFoodIds;
        FoodRecommendationResult result = recommend(
                memberId, limit + excluded.size(), cuisineTypeCodes, categoryCodes
        );
        return new FoodRecommendationResult(
                result.type(),
                result.recommendations().stream()
                        .filter(food -> !excluded.contains(food.id()))
                        .limit(limit)
                        .toList()
        );
    }

    /**
     * 개인 이력을 사용하지 않는 공통 추천 결과를 생성한다.
     *
     * @param type 공통 추천을 선택한 사유
     * @param limit 반환할 추천 음식의 최대 개수
     * @param cuisineTypeCodes 추천 대상 요리 유형 코드
     * @param categoryCodes 추천 대상 카테고리 코드
     * @return 공통 추천 결과
     */
    private FoodRecommendationResult commonRecommendation(
            FoodRecommendationType type,
            int limit,
            Set<String> cuisineTypeCodes,
            Set<String> categoryCodes
    ) {
        return new FoodRecommendationResult(
                type,
                foodService.getRecommendedFoods(limit, cuisineTypeCodes, categoryCodes)
        );
    }
}
