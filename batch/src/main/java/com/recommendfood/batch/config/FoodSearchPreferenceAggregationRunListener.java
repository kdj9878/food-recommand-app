package com.recommendfood.batch.config;

import java.time.Clock;
import java.time.Instant;

import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobExecutionListener;

import com.recommendfood.batch.repository.FoodSearchPreferenceAggregationRunRepository;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceAggregationRun;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceAggregationRunStatus;

/**
 * 검색 선호도 집계 Job의 최종 실행 상태를 저장한다.
 */
public class FoodSearchPreferenceAggregationRunListener
        implements JobExecutionListener {

    private final FoodSearchPreferenceAggregationRunRepository repository;
    private final FoodSearchPreferenceAggregationProperties properties;
    private final Clock clock;

    public FoodSearchPreferenceAggregationRunListener(
            FoodSearchPreferenceAggregationRunRepository repository,
            FoodSearchPreferenceAggregationProperties properties,
            Clock clock
    ) {
        this.repository = repository;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public void afterJob(JobExecution jobExecution) {
        String calculatedAt =
                jobExecution.getJobParameters().getString("calculatedAt");
        if (calculatedAt == null) {
            return;
        }
        repository.save(FoodSearchPreferenceAggregationRun.create(
                properties.policyVersion(),
                Instant.parse(calculatedAt),
                clock.instant(),
                toStatus(jobExecution.getStatus())
        ));
    }

    private FoodSearchPreferenceAggregationRunStatus toStatus(
            BatchStatus status
    ) {
        return switch (status) {
            case COMPLETED -> FoodSearchPreferenceAggregationRunStatus.COMPLETED;
            case FAILED -> FoodSearchPreferenceAggregationRunStatus.FAILED;
            case STOPPED -> FoodSearchPreferenceAggregationRunStatus.STOPPED;
            default -> FoodSearchPreferenceAggregationRunStatus.UNKNOWN;
        };
    }
}
