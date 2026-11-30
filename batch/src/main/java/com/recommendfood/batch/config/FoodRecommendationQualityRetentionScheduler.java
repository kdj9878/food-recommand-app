package com.recommendfood.batch.config;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 설정된 cron에 따라 추천 품질 집계 보존 Job을 실행한다.
 */
@Component
class FoodRecommendationQualityRetentionScheduler {

    private final FoodRecommendationQualityRetentionProperties properties;
    private final FoodRecommendationQualityRetentionJobLauncher launcher;

    FoodRecommendationQualityRetentionScheduler(
            FoodRecommendationQualityRetentionProperties properties,
            FoodRecommendationQualityRetentionJobLauncher launcher
    ) {
        this.properties = properties;
        this.launcher = launcher;
    }

    @Scheduled(cron = "${food-search.recommendation-quality-retention.cron}", zone = "Asia/Seoul")
    void runScheduledRetention() throws Exception {
        if (properties.enabled()) {
            launcher.run("scheduled");
        }
    }
}
