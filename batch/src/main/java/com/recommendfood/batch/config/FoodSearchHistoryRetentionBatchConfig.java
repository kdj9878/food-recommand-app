package com.recommendfood.batch.config;

import java.time.Instant;

import org.springframework.batch.core.Job;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.configuration.annotation.JobScope;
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
import com.recommendfood.batch.service.FoodSearchHistoryRetentionService;

/**
 * 검색 이력 원본 보존 Job 구성
 */
@Configuration
@EnableConfigurationProperties(FoodSearchHistoryRetentionProperties.class)
class FoodSearchHistoryRetentionBatchConfig {

    @Bean
    Job foodSearchHistoryRetentionJob(
            JobRepository jobRepository,
            @Qualifier("foodSearchHistoryRetentionStep") Step step
    ) {
        return new JobBuilder("foodSearchHistoryRetentionJob", jobRepository)
                .start(step)
                .build();
    }

    @Bean
    @JobScope
    Step foodSearchHistoryRetentionStep(
            BatchProcessingRecorder processingRecorder,
            JobRepository jobRepository,
            PlatformTransactionManager transactionManager,
            FoodSearchHistoryRetentionService service,
            @Value("#{jobParameters['requestedAt']}") String requestedAt
    ) {
        return new StepBuilder("foodSearchHistoryRetentionStep", jobRepository)
                .listener(processingRecorder)
                .tasklet((contribution, chunkContext) -> {
                    service.retain(Instant.parse(requestedAt));
                    return RepeatStatus.FINISHED;
                }, transactionManager)
                .build();
    }
}
