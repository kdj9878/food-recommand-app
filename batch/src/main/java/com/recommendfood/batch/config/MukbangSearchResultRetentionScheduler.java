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

    @Scheduled(cron = "${mukbang.search-result-retention.cron}")
    void runScheduledRetention() throws Exception {
        if (!properties.enabled()) {
            log.debug("Mukbang search result retention batch is disabled.");
            return;
        }

        jobLauncher.run("scheduled");
    }
}
