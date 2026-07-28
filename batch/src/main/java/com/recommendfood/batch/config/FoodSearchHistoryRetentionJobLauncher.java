package com.recommendfood.batch.config;

import java.time.Clock;
import java.time.Instant;

import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.explore.JobExplorer;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/**
 * 검색 이력 원본 보존 Job을 실행한다.
 */
@Component
class FoodSearchHistoryRetentionJobLauncher {

    private final JobLauncher jobLauncher;
    private final JobExplorer jobExplorer;
    private final Job job;
    private final Clock clock = Clock.systemUTC();

    FoodSearchHistoryRetentionJobLauncher(
            JobLauncher jobLauncher,
            JobExplorer jobExplorer,
            @Qualifier("foodSearchHistoryRetentionJob") Job job
    ) {
        this.jobLauncher = jobLauncher;
        this.jobExplorer = jobExplorer;
        this.job = job;
    }

    void run(String trigger) throws Exception {
        if (!jobExplorer.findRunningJobExecutions(job.getName()).isEmpty()) {
            return;
        }
        Instant requestedAt = clock.instant();
        jobLauncher.run(job, new JobParametersBuilder()
                .addString("trigger", trigger)
                .addString("requestedAt", requestedAt.toString())
                .toJobParameters());
    }
}
