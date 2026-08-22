package com.recommendfood.batch.config;

import java.time.Instant;

import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobExecutionListener;

import com.recommendfood.batch.service.FoodSearchPreferenceAggregationQualityValidator;

/**
 * 검색 선호도 집계 Job 성공 후 산출물 품질 검증을 실행한다.
 */
public class FoodSearchPreferenceAggregationQualityListener
        implements JobExecutionListener {

    private final FoodSearchPreferenceAggregationQualityValidator validator;
    private final FoodSearchPreferenceAggregationQualityProperties properties;

    /**
     * 집계 품질 검증 listener를 생성한다.
     *
     * @param validator 집계 품질 검증기
     * @param properties 품질 검증 설정
     */
    public FoodSearchPreferenceAggregationQualityListener(
            FoodSearchPreferenceAggregationQualityValidator validator,
            FoodSearchPreferenceAggregationQualityProperties properties
    ) {
        this.validator = validator;
        this.properties = properties;
    }

    /**
     * 성공한 Job에 대해서만 공통 계산 시각 기준 품질 검증을 수행한다.
     *
     * @param jobExecution 완료된 Job 실행 정보
     */
    @Override
    public void afterJob(JobExecution jobExecution) {
        if (!properties.enabled() || jobExecution.getStatus() != BatchStatus.COMPLETED) {
            return;
        }
        validator.validate(Instant.parse(
                jobExecution.getJobParameters().getString("calculatedAt")
        ));
    }
}
