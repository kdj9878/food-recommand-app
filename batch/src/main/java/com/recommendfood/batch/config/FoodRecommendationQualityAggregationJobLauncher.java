package com.recommendfood.batch.config;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import org.springframework.batch.core.Job;
import org.springframework.batch.core.explore.JobExplorer;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/**
 * 추천 품질 집계 Job에 전날 UTC 일자와 계산 시각을 전달한다.
 */
@Component
class FoodRecommendationQualityAggregationJobLauncher {

    private final JobLauncher jobLauncher;
    private final JobExplorer jobExplorer;
    private final Job job;
    private final Clock clock;

    FoodRecommendationQualityAggregationJobLauncher(
            JobLauncher jobLauncher,
            JobExplorer jobExplorer,
            @Qualifier("foodRecommendationQualityAggregationJob") Job job
    ) {
        this.jobLauncher = jobLauncher;
        this.jobExplorer = jobExplorer;
        this.job = job;
        this.clock = Clock.systemUTC();
    }

    void run(String trigger) throws Exception {
        if (!jobExplorer.findRunningJobExecutions(job.getName()).isEmpty()) {
            return;
        }
        Instant calculatedAt = Instant.now(clock);
        LocalDate aggregationDate = calculatedAt
                .atZone(ZoneOffset.UTC)
                .toLocalDate()
                .minusDays(1);
        jobLauncher.run(job, new JobParametersBuilder()
                .addString("trigger", trigger)
                .addString("aggregationDate", aggregationDate.toString())
                .addString("calculatedAt", calculatedAt.toString())
                .toJobParameters());
    }
}
