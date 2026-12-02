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
import com.recommendfood.batch.service.AppleCredentialReencryptionService;

/** Apple credential 재암호화 Job 구성. */
@Configuration
@EnableConfigurationProperties(AppleCredentialReencryptionProperties.class)
class AppleCredentialReencryptionBatchConfig {

    @Bean
    Job appleCredentialReencryptionJob(
            JobRepository jobRepository,
            @Qualifier("appleCredentialReencryptionStep") Step step
    ) {
        return new JobBuilder("appleCredentialReencryptionJob", jobRepository)
                .start(step)
                .build();
    }

    @Bean
    @JobScope
    Step appleCredentialReencryptionStep(
            BatchProcessingRecorder processingRecorder,
            JobRepository jobRepository,
            PlatformTransactionManager transactionManager,
            AppleCredentialReencryptionService service,
            @Value("#{jobParameters['requestedAt']}") String requestedAt
    ) {
        return new StepBuilder("appleCredentialReencryptionStep", jobRepository)
                .listener(processingRecorder)
                .tasklet((contribution, context) -> {
                    service.reencrypt(Instant.parse(requestedAt));
                    return RepeatStatus.FINISHED;
                }, transactionManager)
                .build();
    }
}
