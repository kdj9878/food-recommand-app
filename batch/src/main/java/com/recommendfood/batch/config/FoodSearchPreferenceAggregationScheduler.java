package com.recommendfood.batch.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 설정된 cron에 따라 음식 검색 선호도 집계 Job을 실행한다.
 */
@Component
class FoodSearchPreferenceAggregationScheduler {

    private static final Logger log =
            LoggerFactory.getLogger(FoodSearchPreferenceAggregationScheduler.class);

    private final FoodSearchPreferenceAggregationProperties properties;
    private final FoodSearchPreferenceAggregationJobLauncher jobLauncher;

    FoodSearchPreferenceAggregationScheduler(
            FoodSearchPreferenceAggregationProperties properties,
            FoodSearchPreferenceAggregationJobLauncher jobLauncher
    ) {
        this.properties = properties;
        this.jobLauncher = jobLauncher;
    }

    /**
     * 스케줄이 활성화된 경우 음식 검색 선호도 집계 Job을 실행한다.
     *
     * @throws Exception Job 실행에 실패한 경우
     */
    @Scheduled(cron = "${food-search.preference-aggregation.cron}", zone = "Asia/Seoul")
    void runScheduledAggregation() throws Exception {
        if (!properties.enabled()) {
            log.debug("검색 선호도 집계 배치가 비활성화되어 있습니다.");
            return;
        }
        jobLauncher.run("scheduled");
    }
}
