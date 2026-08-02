package com.recommendfood.batch.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 개인화 추천 품질 일별 집계 배치 설정이다.
 *
 * @param enabled 스케줄 실행 여부
 * @param cron 실행 cron
 */
@ConfigurationProperties(prefix = "food-search.recommendation-quality-aggregation")
public record FoodRecommendationQualityAggregationProperties(
        boolean enabled,
        String cron
) {

    /**
     * 추천 품질 집계 설정을 생성하면서 cron 필수 여부를 검증하고 앞뒤 공백을 제거한다.
     *
     * @throws IllegalArgumentException cron이 비어 있는 경우
     */
    public FoodRecommendationQualityAggregationProperties {
        if (cron == null || cron.isBlank()) {
            throw new IllegalArgumentException("추천 품질 집계 cron이 필요합니다.");
        }
        cron = cron.strip();
    }
}
