package com.recommendfood.batch.config;

import com.recommendfood.batch.service.MukbangCollectionResult;
import com.recommendfood.batch.service.MukbangCollectionService;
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
            JobRepository jobRepository,
            PlatformTransactionManager transactionManager,
            MukbangCollectionService collectionService
    ) {
        return new StepBuilder("mukbangVideoCollectionStep", jobRepository)
                .tasklet((contribution, chunkContext) -> {
                    MukbangCollectionResult result = collectionService.collect();
                    log.info(
                            "Mukbang collection finished. selectedFoods={}, upsertedVideos={}, estimatedYoutubeQuotaUnits={}",
                            result.selectedFoods(),
                            result.upsertedVideos(),
                            result.usedQuotaUnits()
                    );
                    log.info(
                            "Estimated YouTube quota usage. estimatedQuotaUnits={}, searchListCostPerCall={}, videosListCostPerCall={}",
                            result.usedQuotaUnits(),
                            YoutubeQuotaTracker.SEARCH_LIST_COST,
                            YoutubeQuotaTracker.VIDEOS_LIST_COST
                    );
                    return RepeatStatus.FINISHED;
                }, transactionManager)
                .build();
    }
}
