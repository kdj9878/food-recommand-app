package com.recommendfood.batch.config;

import com.recommendfood.batch.service.BatchProcessingRecorder;

import com.recommendfood.batch.service.MukbangCollectionResult;
import com.recommendfood.batch.service.MukbangCollectionMetrics;
import com.recommendfood.batch.service.MukbangCollectionService;
import java.time.Duration;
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
@EnableConfigurationProperties(MukbangCollectionProperties.class)
class MukbangVideoCollectionBatchConfig {

    private static final Logger log = LoggerFactory.getLogger(MukbangVideoCollectionBatchConfig.class);

    @Bean
    Job mukbangVideoCollectionJob(
            JobRepository jobRepository,
            @Qualifier("mukbangVideoCollectionStep") Step mukbangVideoCollectionStep
    ) {
        return new JobBuilder("mukbangVideoCollectionJob", jobRepository)
                .start(mukbangVideoCollectionStep)
                .build();
    }

    @Bean
    Step mukbangVideoCollectionStep(
            BatchProcessingRecorder processingRecorder,
            JobRepository jobRepository,
            PlatformTransactionManager transactionManager,
            MukbangCollectionService collectionService,
            MukbangCollectionMetrics metrics
    ) {
        return new StepBuilder("mukbangVideoCollectionStep", jobRepository)
                .listener(processingRecorder)
                .tasklet((contribution, chunkContext) -> {
                    long startedAt = System.nanoTime();
                    try {
                        MukbangCollectionResult result = collectionService.collect();
                        Duration duration = Duration.ofNanos(System.nanoTime() - startedAt);
                        metrics.recordSuccess(result, duration);
                        log.info(
                                "먹방 수집 완료. processedFoods={}, upsertedVideos={}, estimatedYoutubeQuotaUnits={}, durationMs={}",
                                result.selectedFoods(), result.upsertedVideos(), result.usedQuotaUnits(), duration.toMillis()
                        );
                        return RepeatStatus.FINISHED;
                    } catch (RuntimeException exception) {
                        // 실패 횟수와 실패 시점까지의 처리 시간 보존 후 Spring Batch에 예외 전달
                        metrics.recordFailure(Duration.ofNanos(System.nanoTime() - startedAt));
                        throw exception;
                    }
                }, transactionManager)
                .build();
    }
}
