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

    @Scheduled(cron = "${mukbang.collection.cron}", zone = "Asia/Seoul")
    void runScheduledCollection() throws Exception {
        if (!properties.enabled()) {
            log.debug("먹방 수집 배치가 비활성화되어 있습니다.");
            return;
        }

        jobLauncher.run("scheduled");
    }
}
