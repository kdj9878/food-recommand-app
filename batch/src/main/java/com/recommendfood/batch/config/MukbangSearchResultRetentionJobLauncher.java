package com.recommendfood.batch.config;

import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

@Component
class MukbangSearchResultRetentionJobLauncher {

    private static final Logger log = LoggerFactory.getLogger(MukbangSearchResultRetentionJobLauncher.class);

    private final JobLauncher jobLauncher;
    private final Job mukbangSearchResultRetentionJob;

    MukbangSearchResultRetentionJobLauncher(
            JobLauncher jobLauncher,
            @Qualifier("mukbangSearchResultRetentionJob") Job mukbangSearchResultRetentionJob
    ) {
        this.jobLauncher = jobLauncher;
        this.mukbangSearchResultRetentionJob = mukbangSearchResultRetentionJob;
    }

    void run(String trigger) throws Exception {
        String requestedAt = Instant.now().toString();
        JobParameters jobParameters = new JobParametersBuilder()
                .addString("trigger", trigger)
                .addString("requestedAt", requestedAt)
                .toJobParameters();

        log.info("Launching mukbang search result retention job. trigger={}, requestedAt={}", trigger, requestedAt);
        jobLauncher.run(mukbangSearchResultRetentionJob, jobParameters);
    }
}
