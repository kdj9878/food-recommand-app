package com.recommendfood.batch.config;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 설정된 cron에 따라 검색 이력 원본 보존 Job을 실행한다.
 */
@Component
class FoodSearchHistoryRetentionScheduler {

    private final FoodSearchHistoryRetentionProperties properties;
    private final FoodSearchHistoryRetentionJobLauncher launcher;

    FoodSearchHistoryRetentionScheduler(
            FoodSearchHistoryRetentionProperties properties,
            FoodSearchHistoryRetentionJobLauncher launcher
    ) {
        this.properties = properties;
        this.launcher = launcher;
    }

    @Scheduled(cron = "${food-search.history-retention.cron}", zone = "Asia/Seoul")
    void runScheduledRetention() throws Exception {
        if (properties.enabled()) {
            launcher.run("scheduled");
        }
    }
}
