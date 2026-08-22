package com.recommendfood.batch.config;

import java.time.Clock;
import java.time.LocalDate;

import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.explore.JobExplorer;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/**
 * 추천 품질 집계 보존 Job을 실행한다.
 */
@Component
class FoodRecommendationQualityRetentionJobLauncher {

    private final JobLauncher jobLauncher;
    private final JobExplorer jobExplorer;
    private final Job job;
    private final Clock clock = Clock.systemUTC();

    FoodRecommendationQualityRetentionJobLauncher(
            JobLauncher jobLauncher,
            JobExplorer jobExplorer,
            @Qualifier("foodRecommendationQualityRetentionJob") Job job
    ) {
        this.jobLauncher = jobLauncher;
        this.jobExplorer = jobExplorer;
        this.job = job;
    }

    void run(String trigger) throws Exception {
        if (!jobExplorer.findRunningJobExecutions(job.getName()).isEmpty()) {
            return;
        }
        LocalDate requestedDate = LocalDate.now(clock);
        jobLauncher.run(job, new JobParametersBuilder()
                .addString("trigger", trigger)
                .addString("requestedDate", requestedDate.toString())
                .toJobParameters());
    }
}
