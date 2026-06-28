package com.recommendfood.batch.config;

import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class MukbangVideoCollectionScheduler {

    private static final Logger log = LoggerFactory.getLogger(MukbangVideoCollectionScheduler.class);

    private final MukbangCollectionProperties properties;
    private final JobLauncher jobLauncher;
    private final Job mukbangVideoCollectionJob;

    @Scheduled(cron = "${mukbang.collection.cron}")
    void runScheduledCollection() throws Exception {
        if (!properties.enabled()) {
            log.debug("Mukbang collection batch is disabled.");
            return;
        }

        JobParameters jobParameters = new JobParametersBuilder()
                .addString("requestedAt", Instant.now().toString())
                .toJobParameters();
        jobLauncher.run(mukbangVideoCollectionJob, jobParameters);
    }
}
