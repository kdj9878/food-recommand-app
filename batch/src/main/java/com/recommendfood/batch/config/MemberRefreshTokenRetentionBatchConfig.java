package com.recommendfood.batch.config;

import java.time.Instant;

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
import com.recommendfood.batch.service.MemberRefreshTokenRetentionService;

/**
 * 폐기·만료 Refresh Token 감사 레코드 보존 Job 구성
 */
@Configuration
@EnableConfigurationProperties(MemberRefreshTokenRetentionProperties.class)
class MemberRefreshTokenRetentionBatchConfig {

    @Bean
    Job memberRefreshTokenRetentionJob(
            JobRepository jobRepository,
            @Qualifier("memberRefreshTokenRetentionStep") Step step
    ) {
        return new JobBuilder("memberRefreshTokenRetentionJob", jobRepository)
                .start(step)
                .build();
    }

    @Bean
    @JobScope
    Step memberRefreshTokenRetentionStep(
            BatchProcessingRecorder processingRecorder,
            JobRepository jobRepository,
            PlatformTransactionManager transactionManager,
            MemberRefreshTokenRetentionService service,
            @Value("#{jobParameters['requestedAt']}") String requestedAt
    ) {
        return new StepBuilder("memberRefreshTokenRetentionStep", jobRepository)
                .listener(processingRecorder)
                .tasklet((contribution, context) -> {
                    service.retain(Instant.parse(requestedAt));
                    return RepeatStatus.FINISHED;
                }, transactionManager)
                .build();
    }
}
