package com.recommendfood.batch.config;

import java.time.Clock;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.explore.JobExplorer;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/**
 * 음식 검색 선호도 집계 Job에 실행 식별자와 계산 기준 시각을 전달한다.
 */
@Component
class FoodSearchPreferenceAggregationJobLauncher {

    private static final Logger log =
            LoggerFactory.getLogger(FoodSearchPreferenceAggregationJobLauncher.class);

    private final JobLauncher jobLauncher;
    private final JobExplorer jobExplorer;
    private final Job job;
    private final Clock clock;

    FoodSearchPreferenceAggregationJobLauncher(
            JobLauncher jobLauncher,
            JobExplorer jobExplorer,
            @Qualifier("foodSearchPreferenceAggregationJob") Job job
    ) {
        this.jobLauncher = jobLauncher;
        this.jobExplorer = jobExplorer;
        this.job = job;
        this.clock = Clock.systemUTC();
    }

    /**
     * 음식 검색 선호도 집계 Job을 실행한다.
     *
     * @param trigger 실행 원인
     * @throws Exception Job 실행에 실패한 경우
     */
    void run(String trigger) throws Exception {
        if (!jobExplorer.findRunningJobExecutions(job.getName()).isEmpty()) {
            log.warn("검색 선호도 집계 Job이 이미 실행 중이어서 새 실행을 건너뜁니다.");
            return;
        }
        Instant calculatedAt = Instant.now(clock);
        JobParameters parameters = new JobParametersBuilder()
                .addString("trigger", trigger)
                .addString("requestedAt", calculatedAt.toString())
                .addString("calculatedAt", calculatedAt.toString())
                .toJobParameters();
        log.info(
                "검색 선호도 집계 Job을 실행합니다. trigger={}, calculatedAt={}",
                trigger,
                calculatedAt
        );
        jobLauncher.run(job, parameters);
    }
}
