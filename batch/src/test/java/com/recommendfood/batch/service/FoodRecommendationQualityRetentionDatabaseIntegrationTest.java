package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.batch.config.FoodRecommendationQualityRetentionProperties;
import com.recommendfood.batch.config.FoodSearchPreferenceAggregationProperties;
import com.recommendfood.batch.repository.FoodRecommendationQualityAggregateRepository;
import com.recommendfood.batch.repository.FoodRecommendationExposureEventRepository;
import com.recommendfood.batch.repository.FoodSearchSessionBatchRepository;
import com.recommendfood.batch.repository.FoodSelectionEventBatchRepository;
import com.recommendfood.common.domain.searchhistory.FoodRecommendationQualityAggregate;
import com.recommendfood.common.domain.searchhistory.FoodRecommendationType;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/**
 * 추천 품질 보존 배치가 활성·롤백 정책 데이터를 보호하는지 H2 DB로 검증한다.
 */
@DataJpaTest
@Import(FoodRecommendationQualityRetentionChunkService.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class FoodRecommendationQualityRetentionDatabaseIntegrationTest {

    private static final LocalDate REQUESTED_DATE = LocalDate.of(2026, 7, 28);
    private static final LocalDate EXPIRED_DATE = LocalDate.of(2024, 7, 27);

    @Autowired
    FoodRecommendationQualityAggregateRepository repository;

    @Autowired
    FoodRecommendationQualityRetentionChunkService chunkService;

    @Autowired
    FoodRecommendationExposureEventRepository exposureRepository;

    @Autowired
    FoodSelectionEventBatchRepository selectionRepository;

    @Autowired
    FoodSearchSessionBatchRepository sessionRepository;

    @AfterEach
    void cleanUp() {
        repository.deleteAllInBatch();
    }

    @DisplayName("만료된 품질 집계 중 활성·롤백 정책은 보존한다")
    @Test
    void protectsActiveAndRollbackPolicies() {
        repository.saveAllAndFlush(List.of(
                aggregate("v1"),
                aggregate("v2"),
                aggregate("v3")
        ));
        var service = new FoodRecommendationQualityRetentionService(
                new FoodRecommendationQualityRetentionProperties(
                        true,
                        "0 30 6 * * *",
                        Period.ofMonths(24),
                        1,
                        List.of("v2")
                ),
                aggregationProperties("v3"),
                chunkService,
                new FoodSearchDataLifecycleMetrics(new SimpleMeterRegistry()),
                new FoodSearchDataLifecycleBacklogService(
                        exposureRepository,
                        selectionRepository,
                        sessionRepository,
                        repository
                )
        );

        assertThat(service.retain(REQUESTED_DATE)).isEqualTo(1);
        assertThat(repository.findByAggregationDateAndPolicyVersionAndRecommendationType(
                EXPIRED_DATE,
                "v1",
                FoodRecommendationType.PERSONALIZED
        )).isEmpty();
        assertThat(repository.findByAggregationDateAndPolicyVersionAndRecommendationType(
                EXPIRED_DATE,
                "v2",
                FoodRecommendationType.PERSONALIZED
        )).isPresent();
        assertThat(repository.findByAggregationDateAndPolicyVersionAndRecommendationType(
                EXPIRED_DATE,
                "v3",
                FoodRecommendationType.PERSONALIZED
        )).isPresent();
    }

    /**
     * 지정한 정책 버전의 만료된 추천 품질 집계를 생성한다.
     *
     * @param policyVersion 추천 점수 정책 버전
     * @return 저장 가능한 추천 품질 집계
     */
    private FoodRecommendationQualityAggregate aggregate(String policyVersion) {
        return FoodRecommendationQualityAggregate.create(
                EXPIRED_DATE,
                policyVersion,
                10,
                2,
                new BigDecimal("0.20000000"),
                new BigDecimal("1.5000"),
                new BigDecimal("0.80000000"),
                new BigDecimal("0.20000000"),
                Instant.parse("2024-07-28T00:10:00Z")
        );
    }

    /**
     * 실제 생성자 검증을 통과하는 검색 선호도 집계 설정을 생성한다.
     *
     * @param policyVersion 활성 정책 버전
     * @return 테스트에 사용할 집계 설정
     */
    private FoodSearchPreferenceAggregationProperties aggregationProperties(
            String policyVersion
    ) {
        return new FoodSearchPreferenceAggregationProperties(
                true,
                "0 0 5 * * *",
                100,
                new BigDecimal("4.0"),
                new BigDecimal("3.0"),
                new BigDecimal("2.0"),
                new BigDecimal("1.0"),
                java.time.Duration.ofDays(30),
                java.time.Duration.ofDays(90),
                policyVersion
        );
    }
}
