package com.recommendfood.batch.config;

import java.time.Instant;
import java.time.Clock;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.item.ItemReader;
import org.springframework.batch.item.ItemWriter;
import org.springframework.batch.item.database.JpaPagingItemReader;
import org.springframework.batch.item.database.builder.JpaPagingItemReaderBuilder;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

import com.recommendfood.batch.service.BatchProcessingRecorder;
import com.recommendfood.batch.service.FoodSearchPreferenceAggregationCoordinator;
import com.recommendfood.batch.service.FoodSearchPreferenceAggregationQualityValidator;
import com.recommendfood.batch.service.FoodSearchPreferenceConsentCleanupService;
import com.recommendfood.batch.repository.FoodSearchPreferenceAggregationRunRepository;

import jakarta.persistence.EntityManagerFactory;

/**
 * 회원별 음식 검색 선호도를 chunk 단위로 집계하는 Spring Batch Job 구성이다.
 */
@Configuration
@EnableConfigurationProperties({
        FoodSearchPreferenceAggregationProperties.class,
        FoodSearchPreferenceAggregationQualityProperties.class,
        FoodSearchRepeatDecayProperties.class,
        FoodSearchBehaviorWeightProperties.class,
        HistoryUsageConsentBatchProperties.class
})
class FoodSearchPreferenceAggregationBatchConfig {

    private static final Logger log =
            LoggerFactory.getLogger(FoodSearchPreferenceAggregationBatchConfig.class);

    @Bean
    Clock foodSearchPreferenceAggregationClock() {
        return Clock.systemUTC();
    }

    /**
     * 음식 검색 선호도 집계 Job을 생성한다.
     */
    @Bean
    Job foodSearchPreferenceAggregationJob(
            JobRepository jobRepository,
            @Qualifier("foodSearchPreferenceConsentCleanupStep") Step cleanupStep,
            @Qualifier("foodSearchPreferenceAggregationStep") Step step,
            FoodSearchPreferenceAggregationQualityListener qualityListener,
            FoodSearchPreferenceAggregationRunListener runListener
    ) {
        return new JobBuilder("foodSearchPreferenceAggregationJob", jobRepository)
                .start(cleanupStep)
                .next(step)
                .listener(qualityListener)
                .listener(runListener)
                .build();
    }

    /**
     * 집계 대상 조회 전에 미동의 회원의 기존 집계와 캐시를 정리하는 Step을 생성한다.
     */
    @Bean
    Step foodSearchPreferenceConsentCleanupStep(
            BatchProcessingRecorder processingRecorder,
            JobRepository jobRepository,
            PlatformTransactionManager transactionManager,
            FoodSearchPreferenceConsentCleanupService cleanupService
    ) {
        return new StepBuilder(
                "foodSearchPreferenceConsentCleanupStep",
                jobRepository
        ).listener(processingRecorder).tasklet((contribution, context) -> {
            int memberCount = cleanupService.cleanup();
            log.info("미동의 회원 검색 선호도 집계를 정리했습니다. memberCount={}", memberCount);
            return null;
        }, transactionManager).build();
    }

    @Bean
    FoodSearchPreferenceAggregationRunListener
            foodSearchPreferenceAggregationRunListener(
                    FoodSearchPreferenceAggregationRunRepository repository,
                    FoodSearchPreferenceAggregationProperties properties,
                    Clock clock
            ) {
        return new FoodSearchPreferenceAggregationRunListener(
                repository,
                properties,
                clock
        );
    }

    /**
     * 집계 Job 완료 후 실행할 품질 검증 listener를 생성한다.
     */
    @Bean
    FoodSearchPreferenceAggregationQualityListener
            foodSearchPreferenceAggregationQualityListener(
                    FoodSearchPreferenceAggregationQualityValidator validator,
                    FoodSearchPreferenceAggregationQualityProperties properties
            ) {
        return new FoodSearchPreferenceAggregationQualityListener(
                validator,
                properties
        );
    }

    /**
     * 회원 ID를 읽어 회원별 독립 트랜잭션으로 집계하는 chunk Step을 생성한다.
     */
    @Bean
    Step foodSearchPreferenceAggregationStep(
            BatchProcessingRecorder processingRecorder,
            JobRepository jobRepository,
            PlatformTransactionManager transactionManager,
            @Qualifier("foodSearchPreferenceMemberReader") ItemReader<UUID> reader,
            @Qualifier("foodSearchPreferenceMemberWriter") ItemWriter<UUID> writer,
            FoodSearchPreferenceAggregationProperties properties
    ) {
        return new StepBuilder("foodSearchPreferenceAggregationStep", jobRepository)
                .listener(processingRecorder)
                .<UUID, UUID>chunk(properties.memberChunkSize(), transactionManager)
                .reader(reader)
                .writer(writer)
                .build();
    }

    /**
     * 조회 기간 안에 검색 이력이 있는 고유 회원 ID를 페이지 단위로 읽는다.
     */
    @Bean
    @StepScope
    JpaPagingItemReader<UUID> foodSearchPreferenceMemberReader(
            EntityManagerFactory entityManagerFactory,
            FoodSearchPreferenceAggregationProperties properties,
            HistoryUsageConsentBatchProperties consentProperties,
            @Value("#{jobParameters['calculatedAt']}") String calculatedAt
    ) {
        Instant referenceTime = Instant.parse(calculatedAt);
        return new JpaPagingItemReaderBuilder<UUID>()
                .name("foodSearchPreferenceMemberReader")
                .entityManagerFactory(entityManagerFactory)
                .queryString("""
                        select distinct session.memberId
                        from FoodSearchSession session
                        where session.searchedAt >= :searchedAt
                          and exists (
                              select consent.memberId
                              from MemberHistoryUsageConsentView consent
                              where consent.memberId = session.memberId
                                and consent.state = 'CONSENTED'
                                and consent.policyVersion = :policyVersion
                          )
                        order by session.memberId
                        """)
                .parameterValues(Map.of(
                        "searchedAt",
                        referenceTime.minus(properties.lookbackPeriod()),
                        "policyVersion",
                        consentProperties.policyVersion()
                ))
                .pageSize(properties.memberChunkSize())
                // UUID 조회 결과를 엔티티로 detach하지 않도록 Reader 전용 트랜잭션 사용
                .transacted(true)
                .saveState(true)
                .build();
    }

    /**
     * 한 chunk의 회원을 동일 계산 기준 시각으로 집계한다.
     */
    @Bean
    @StepScope
    ItemWriter<UUID> foodSearchPreferenceMemberWriter(
            FoodSearchPreferenceAggregationCoordinator aggregationCoordinator,
            @Value("#{jobParameters['calculatedAt']}") String calculatedAt
    ) {
        Instant referenceTime = Instant.parse(calculatedAt);
        return chunk -> {
            int aggregateCount = 0;
            for (UUID memberId : chunk) {
                aggregateCount += aggregationCoordinator.aggregateAndInvalidate(
                        memberId,
                        referenceTime
                );
            }
            log.info(
                    "검색 선호도 집계 chunk를 완료했습니다. memberCount={}, aggregateCount={}, calculatedAt={}",
                    chunk.size(),
                    aggregateCount,
                    referenceTime
            );
        };
    }
}
