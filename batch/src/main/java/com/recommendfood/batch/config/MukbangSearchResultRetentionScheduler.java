package com.recommendfood.batch.config;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class MukbangSearchResultRetentionScheduler {

    private static final Logger log = LoggerFactory.getLogger(MukbangSearchResultRetentionScheduler.class);

    private final MukbangSearchResultRetentionProperties properties;
    private final MukbangSearchResultRetentionJobLauncher jobLauncher;

    @Scheduled(cron = "${mukbang.search-result-retention.cron}", zone = "Asia/Seoul")
    void runScheduledRetention() throws Exception {
        if (!properties.enabled()) {
            log.debug("먹방 검색 결과 보존 배치가 비활성화되어 있습니다.");
            return;
        }

        jobLauncher.run("scheduled");
    }
}
