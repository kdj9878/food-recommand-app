package com.recommendfood.batch.config;

import java.time.Instant;
import java.time.LocalDate;

import org.springframework.batch.core.Job;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.configuration.annotation.JobScope;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

import com.recommendfood.batch.service.BatchProcessingRecorder;
import com.recommendfood.batch.service.FoodRecommendationQualityAggregationService;

/**
 * 개인화 추천 품질을 UTC 일자별로 집계하는 Spring Batch Job 구성이다.
 */
@Configuration
@EnableConfigurationProperties(FoodRecommendationQualityAggregationProperties.class)
class FoodRecommendationQualityAggregationBatchConfig {

    @Bean
    Job foodRecommendationQualityAggregationJob(
            JobRepository jobRepository,
            @Qualifier("foodRecommendationQualityAggregationStep") Step step
    ) {
        return new JobBuilder(
                "foodRecommendationQualityAggregationJob",
                jobRepository
        )
                .start(step)
                .build();
    }

    @Bean
    @JobScope
    Step foodRecommendationQualityAggregationStep(
            BatchProcessingRecorder processingRecorder,
            JobRepository jobRepository,
            PlatformTransactionManager transactionManager,
            FoodRecommendationQualityAggregationService service,
            @Value("#{jobParameters['aggregationDate']}") String aggregationDate,
            @Value("#{jobParameters['calculatedAt']}") String calculatedAt
    ) {
        return new StepBuilder(
                "foodRecommendationQualityAggregationStep",
                jobRepository
        ).listener(processingRecorder)
                .tasklet((contribution, context) -> {
                    service.aggregate(
                            LocalDate.parse(aggregationDate),
                            Instant.parse(calculatedAt)
                    );
                    return null;
                }, transactionManager)
                .build();
    }
}
