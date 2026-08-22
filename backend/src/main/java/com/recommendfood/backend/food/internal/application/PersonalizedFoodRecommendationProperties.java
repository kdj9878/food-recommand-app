package com.recommendfood.backend.food.internal.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 개인화 추천 후보 조회 범위를 정의한다.
 *
 * @param enabled 검색 이력 기반 개인화 추천 활성화 여부
 * @param fallbackEnabled 점수 계산 실패 시 무작위 후보 fallback 허용 여부
 * @param candidatePoolMultiplier 최종 반환 개수 대비 점수 계산 후보 배수
 */
@ConfigurationProperties(prefix = "app.food.personalized-recommendation")
public record PersonalizedFoodRecommendationProperties(
        boolean enabled,
        boolean fallbackEnabled,
        int candidatePoolMultiplier
) {

    /**
     * 후보 배수가 1 이상인지 검증한다.
     *
     * @throws IllegalArgumentException 후보 배수가 1보다 작은 경우
     */
    public PersonalizedFoodRecommendationProperties {
        if (candidatePoolMultiplier < 1) {
            throw new IllegalArgumentException("개인화 추천 후보 배수는 1 이상이어야 합니다.");
        }
    }
}
