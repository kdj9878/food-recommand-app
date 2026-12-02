package com.recommendfood.batch.config;

import java.time.LocalDate;

import org.springframework.batch.core.Job;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.configuration.annotation.JobScope;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.repeat.RepeatStatus;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

import com.recommendfood.batch.service.BatchProcessingRecorder;
import com.recommendfood.batch.service.FoodRecommendationQualityRetentionService;

/**
 * 추천 품질 집계 보존 Job 구성
 */
@Configuration
@EnableConfigurationProperties(
        FoodRecommendationQualityRetentionProperties.class
)
class FoodRecommendationQualityRetentionBatchConfig {

    @Bean
    Job foodRecommendationQualityRetentionJob(
            JobRepository jobRepository,
            @Qualifier("foodRecommendationQualityRetentionStep") Step step
    ) {
        return new JobBuilder(
                "foodRecommendationQualityRetentionJob",
                jobRepository
        ).start(step).build();
    }

    @Bean
    @JobScope
    Step foodRecommendationQualityRetentionStep(
            BatchProcessingRecorder processingRecorder,
            JobRepository jobRepository,
            PlatformTransactionManager transactionManager,
            FoodRecommendationQualityRetentionService service,
            @Value("#{jobParameters['requestedDate']}") String requestedDate
    ) {
        return new StepBuilder(
                "foodRecommendationQualityRetentionStep",
                jobRepository
        ).listener(processingRecorder).tasklet((contribution, context) -> {
            service.retain(LocalDate.parse(requestedDate));
            return RepeatStatus.FINISHED;
        }, transactionManager).build();
    }
}
