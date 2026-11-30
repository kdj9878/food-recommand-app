package com.recommendfood.batch.config;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 설정된 cron에 따라 개인화 추천 품질 집계 Job을 실행한다.
 */
@Component
class FoodRecommendationQualityAggregationScheduler {

    private final FoodRecommendationQualityAggregationProperties properties;
    private final FoodRecommendationQualityAggregationJobLauncher launcher;

    FoodRecommendationQualityAggregationScheduler(
            FoodRecommendationQualityAggregationProperties properties,
            FoodRecommendationQualityAggregationJobLauncher launcher
    ) {
        this.properties = properties;
        this.launcher = launcher;
    }

    @Scheduled(cron = "${food-search.recommendation-quality-aggregation.cron}", zone = "Asia/Seoul")
    void runScheduledAggregation() throws Exception {
        if (properties.enabled()) {
            launcher.run("scheduled");
        }
    }
}
