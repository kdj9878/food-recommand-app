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
import com.recommendfood.batch.service.MemberTombstoneRetentionService;

/**
 * 탈퇴 회원 tombstone 보존 Job 구성
 */
@Configuration
@EnableConfigurationProperties(MemberTombstoneRetentionProperties.class)
class MemberTombstoneRetentionBatchConfig {

    @Bean
    Job memberTombstoneRetentionJob(
            JobRepository jobRepository,
            @Qualifier("memberTombstoneRetentionStep") Step step
    ) {
        return new JobBuilder("memberTombstoneRetentionJob", jobRepository)
                .start(step)
                .build();
    }

    @Bean
    @JobScope
    Step memberTombstoneRetentionStep(
            BatchProcessingRecorder processingRecorder,
            JobRepository jobRepository,
            PlatformTransactionManager transactionManager,
            MemberTombstoneRetentionService service,
            @Value("#{jobParameters['requestedAt']}") String requestedAt
    ) {
        return new StepBuilder("memberTombstoneRetentionStep", jobRepository)
                .listener(processingRecorder)
                .tasklet((contribution, context) -> {
                    service.retain(Instant.parse(requestedAt));
                    return RepeatStatus.FINISHED;
                }, transactionManager)
                .build();
    }
}
