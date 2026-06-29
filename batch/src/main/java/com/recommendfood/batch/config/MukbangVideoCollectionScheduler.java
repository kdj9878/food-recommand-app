package com.recommendfood.batch.config;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class MukbangVideoCollectionScheduler {

    private static final Logger log = LoggerFactory.getLogger(MukbangVideoCollectionScheduler.class);

    private final MukbangCollectionProperties properties;
    private final MukbangVideoCollectionJobLauncher jobLauncher;

    @Scheduled(cron = "${mukbang.collection.cron}")
    void runScheduledCollection() throws Exception {
        if (!properties.enabled()) {
            log.debug("Mukbang collection batch is disabled.");
            return;
        }

        jobLauncher.run("scheduled");
    }
}
