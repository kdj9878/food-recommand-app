package com.recommendfood.batch.config;

import com.recommendfood.batch.service.BatchProcessingRecorder;

import com.recommendfood.batch.service.MukbangSearchResultRetentionService;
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
            BatchProcessingRecorder processingRecorder,
            JobRepository jobRepository,
            PlatformTransactionManager transactionManager,
            MukbangSearchResultRetentionService retentionService,
            MukbangSearchResultRetentionProperties properties
    ) {
        return new StepBuilder("mukbangSearchResultRetentionStep", jobRepository)
                .listener(processingRecorder)
                .tasklet((contribution, chunkContext) -> {
                    int deletedCount = retentionService.cleanup();
                    log.info(
                            "먹방 검색 결과 보존 작업이 완료되었습니다. maxResultsPerQuery={}, deleteBatchSize={}, deletedCount={}",
                            properties.maxResultsPerQuery(),
                            properties.deleteBatchSize(),
                            deletedCount
                    );
                    return RepeatStatus.FINISHED;
                }, transactionManager)
                .build();
    }
}
