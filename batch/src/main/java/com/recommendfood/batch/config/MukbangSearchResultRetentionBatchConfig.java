package com.recommendfood.batch.config;

import com.recommendfood.batch.service.MukbangSearchResultRetentionService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.repeat.RepeatStatus;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration
@RequiredArgsConstructor
@EnableConfigurationProperties(MukbangSearchResultRetentionProperties.class)
class MukbangSearchResultRetentionBatchConfig {

    private static final Logger log = LoggerFactory.getLogger(MukbangSearchResultRetentionBatchConfig.class);

    @Bean
    Job mukbangSearchResultRetentionJob(
            JobRepository jobRepository,
            @Qualifier("mukbangSearchResultRetentionStep") Step mukbangSearchResultRetentionStep
    ) {
        return new JobBuilder("mukbangSearchResultRetentionJob", jobRepository)
                .start(mukbangSearchResultRetentionStep)
                .build();
    }

    @Bean
    Step mukbangSearchResultRetentionStep(
            JobRepository jobRepository,
            PlatformTransactionManager transactionManager,
            MukbangSearchResultRetentionService retentionService,
            MukbangSearchResultRetentionProperties properties
    ) {
        return new StepBuilder("mukbangSearchResultRetentionStep", jobRepository)
                .tasklet((contribution, chunkContext) -> {
                    int deletedCount = retentionService.cleanup();
                    log.info(
                            "Mukbang search result retention finished. maxResultsPerQuery={}, deleteBatchSize={}, deletedCount={}",
                            properties.maxResultsPerQuery(),
                            properties.deleteBatchSize(),
                            deletedCount
                    );
                    return RepeatStatus.FINISHED;
                }, transactionManager)
                .build();
    }
}
