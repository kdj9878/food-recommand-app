package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.recommendfood.batch.config.FoodSearchHistoryRetentionProperties;
import com.recommendfood.batch.config.FoodSearchPreferenceAggregationProperties;
import com.recommendfood.batch.repository.FoodRecommendationExposureEventRepository;
import com.recommendfood.batch.repository.FoodRecommendationQualityAggregateRepository;
import com.recommendfood.batch.repository.FoodSearchPreferenceAggregationRunRepository;
import com.recommendfood.batch.repository.FoodSearchSessionBatchRepository;
import com.recommendfood.batch.repository.FoodSelectionEventBatchRepository;
import com.recommendfood.common.domain.searchhistory.FoodRecommendationExposureEvent;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceAggregationRun;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceAggregationRunStatus;
import com.recommendfood.common.domain.searchhistory.FoodSearchSession;
import com.recommendfood.common.domain.searchhistory.FoodSelectionEvent;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/**
 * 검색 이력 보존 배치의 경계 조건과 chunk 트랜잭션을 H2 DB로 검증한다.
 */
@DataJpaTest
@Import(FoodSearchHistoryRetentionChunkService.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class FoodSearchHistoryRetentionDatabaseIntegrationTest {

    private static final Instant REQUESTED_AT =
            Instant.parse("2026-07-28T00:00:00Z");
    private static final Instant CUTOFF = REQUESTED_AT.minus(Duration.ofDays(90));

    @Autowired
    FoodRecommendationExposureEventRepository exposureRepository;

    @Autowired
    FoodSelectionEventBatchRepository selectionRepository;

    @Autowired
    FoodSearchSessionBatchRepository sessionRepository;

    @Autowired
    FoodSearchPreferenceAggregationRunRepository runRepository;

    @Autowired
    FoodRecommendationQualityAggregateRepository qualityRepository;

    @Autowired
    FoodSearchHistoryRetentionChunkService chunkService;

    @Autowired
    PlatformTransactionManager transactionManager;

    @AfterEach
    void cleanUp() {
        exposureRepository.deleteAllInBatch();
        selectionRepository.deleteAllInBatch();
        sessionRepository.deleteAllInBatch();
        runRepository.deleteAllInBatch();
    }

    @DisplayName("90일 경계보다 오래된 원본만 삭제하고 경계 시각 데이터는 보존한다")
    @Test
    void deletesOnlySourcesOlderThanNinetyDayBoundary() {
        Instant expiredAt = CUTOFF.minusSeconds(1);
        FoodSearchSession expiredSession = session(expiredAt);
        FoodSearchSession boundarySession = session(CUTOFF);
        sessionRepository.saveAllAndFlush(List.of(expiredSession, boundarySession));
        FoodSelectionEvent expiredSelection = selection(expiredSession, expiredAt);
        FoodSelectionEvent boundarySelection = selection(boundarySession, CUTOFF);
        selectionRepository.saveAllAndFlush(List.of(expiredSelection, boundarySelection));
        FoodRecommendationExposureEvent expiredExposure = exposure(expiredAt);
        FoodRecommendationExposureEvent boundaryExposure = exposure(CUTOFF);
        exposureRepository.saveAllAndFlush(List.of(expiredExposure, boundaryExposure));
        saveCompletedAggregation();

        FoodSearchHistoryRetentionService.Result result = service(chunkService, 1)
                .retain(REQUESTED_AT);

        assertThat(result.skipped()).isFalse();
        assertThat(result.exposureCount()).isEqualTo(1);
        assertThat(result.selectionCount()).isEqualTo(1);
        assertThat(result.sessionCount()).isEqualTo(1);
        assertThat(exposureRepository.findById(expiredExposure.getId())).isEmpty();
        assertThat(exposureRepository.findById(boundaryExposure.getId())).isPresent();
        assertThat(selectionRepository.findById(expiredSelection.getId())).isEmpty();
        assertThat(selectionRepository.findById(boundarySelection.getId())).isPresent();
        assertThat(sessionRepository.findById(expiredSession.getId())).isEmpty();
        assertThat(sessionRepository.findById(boundarySession.getId())).isPresent();
    }

    @DisplayName("완료된 집계가 없으면 만료된 검색 이력을 삭제하지 않는다")
    @Test
    void blocksDeletionWithoutCompletedAggregation() {
        FoodSearchSession expiredSession = session(CUTOFF.minusSeconds(1));
        sessionRepository.saveAndFlush(expiredSession);

        FoodSearchHistoryRetentionService.Result result = service(chunkService, 1)
                .retain(REQUESTED_AT);

        assertThat(result.skipped()).isTrue();
        assertThat(sessionRepository.findById(expiredSession.getId())).isPresent();
    }

    @DisplayName("chunk 삭제는 호출한 트랜잭션이 롤백되어도 독립적으로 커밋된다")
    @Test
    void commitsChunkInIndependentTransaction() {
        FoodSearchSession expiredSession = session(CUTOFF.minusSeconds(1));
        sessionRepository.saveAndFlush(expiredSession);
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);

        transaction.executeWithoutResult(status -> {
            assertThat(chunkService.deleteSessionChunk(CUTOFF, 1)).isEqualTo(1);
            status.setRollbackOnly();
        });

        assertThat(sessionRepository.findById(expiredSession.getId())).isEmpty();
    }

    @DisplayName("중간 실패 전 커밋된 chunk를 유지하고 재실행에서 나머지를 삭제한다")
    @Test
    void resumesAfterIntermediateFailure() {
        sessionRepository.saveAllAndFlush(List.of(
                session(CUTOFF.minusSeconds(2)),
                session(CUTOFF.minusSeconds(1))
        ));
        saveCompletedAggregation();
        FoodSearchHistoryRetentionChunkService failingChunkService =
                new FailOnceRetentionChunkService(
                        exposureRepository,
                        selectionRepository,
                        sessionRepository,
                        chunkService
                );

        assertThatThrownBy(() -> service(failingChunkService, 1).retain(REQUESTED_AT))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("simulated failure");
        assertThat(sessionRepository.count()).isEqualTo(1);

        FoodSearchHistoryRetentionService.Result retried = service(chunkService, 1)
                .retain(REQUESTED_AT);

        assertThat(retried.sessionCount()).isEqualTo(1);
        assertThat(sessionRepository.count()).isZero();
    }

    /**
     * 실제 Repository와 지정한 chunk 구현을 사용하는 보존 서비스를 생성한다.
     *
     * @param retentionChunkService chunk 삭제 구현
     * @param chunkSize 한 트랜잭션에서 삭제할 최대 행 수
     * @return 테스트에 사용할 검색 이력 보존 서비스
     */
    private FoodSearchHistoryRetentionService service(
            FoodSearchHistoryRetentionChunkService retentionChunkService,
            int chunkSize
    ) {
        return new FoodSearchHistoryRetentionService(
                new FoodSearchHistoryRetentionProperties(
                        true,
                        "0 0 6 * * *",
                        Duration.ofDays(90),
                        chunkSize
                ),
                aggregationProperties("v1"),
                runRepository,
                retentionChunkService,
                new FoodSearchDataLifecycleMetrics(new SimpleMeterRegistry()),
                new FoodSearchDataLifecycleBacklogService(
                        exposureRepository,
                        selectionRepository,
                        sessionRepository,
                        qualityRepository
                )
        );
    }

    /**
     * 원본 삭제를 허용하는 완료 상태의 집계 실행 기록을 저장한다.
     */
    private void saveCompletedAggregation() {
        runRepository.saveAndFlush(FoodSearchPreferenceAggregationRun.create(
                "v1",
                CUTOFF,
                CUTOFF.plusSeconds(1),
                FoodSearchPreferenceAggregationRunStatus.COMPLETED
        ));
    }

    /**
     * 지정한 검색 시각을 가진 테스트 검색 세션을 생성한다.
     *
     * @param searchedAt 검색 확정 시각
     * @return 저장 가능한 검색 세션
     */
    private FoodSearchSession session(Instant searchedAt) {
        return FoodSearchSession.create(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "라멘",
                List.of("JP"),
                List.of("NOODLE"),
                List.of("HOT"),
                1,
                searchedAt
        );
    }

    /**
     * 검색 세션에 연결된 테스트 음식 선택 이벤트를 생성한다.
     *
     * @param session 선택이 발생한 검색 세션
     * @param occurredAt 선택 발생 시각
     * @return 저장 가능한 음식 선택 이벤트
     */
    private FoodSelectionEvent selection(
            FoodSearchSession session,
            Instant occurredAt
    ) {
        return FoodSelectionEvent.create(
                session.getMemberId(),
                UUID.randomUUID(),
                session.getId(),
                1L,
                0,
                occurredAt
        );
    }

    /**
     * 지정한 노출 시각을 가진 테스트 추천 노출 이벤트를 생성한다.
     *
     * @param exposedAt 추천 노출 시각
     * @return 저장 가능한 추천 노출 이벤트
     */
    private FoodRecommendationExposureEvent exposure(Instant exposedAt) {
        return FoodRecommendationExposureEvent.create(
                UUID.randomUUID(),
                UUID.randomUUID(),
                1L,
                0,
                "v1",
                exposedAt
        );
    }

    /**
     * 실제 생성자 검증을 통과하는 검색 선호도 집계 설정을 생성한다.
     *
     * @param policyVersion 집계 정책 버전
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
                Duration.ofDays(30),
                Duration.ofDays(90),
                policyVersion
        );
    }

    /**
     * 첫 검색 세션 chunk는 실제 서비스에 위임하고 다음 호출부터 실패시키는 테스트 구현
     */
    private static class FailOnceRetentionChunkService
            extends FoodSearchHistoryRetentionChunkService {

        private final FoodSearchHistoryRetentionChunkService delegate;
        private int sessionCalls;

        FailOnceRetentionChunkService(
                FoodRecommendationExposureEventRepository exposureRepository,
                FoodSelectionEventBatchRepository selectionRepository,
                FoodSearchSessionBatchRepository sessionRepository,
                FoodSearchHistoryRetentionChunkService delegate
        ) {
            super(exposureRepository, selectionRepository, sessionRepository);
            this.delegate = delegate;
        }

        @Override
        public int deleteExposureChunk(Instant cutoff, int chunkSize) {
            return delegate.deleteExposureChunk(cutoff, chunkSize);
        }

        @Override
        public int deleteSelectionChunk(Instant cutoff, int chunkSize) {
            return delegate.deleteSelectionChunk(cutoff, chunkSize);
        }

        @Override
        public int deleteSessionChunk(Instant cutoff, int chunkSize) {
            if (sessionCalls++ == 0) {
                return delegate.deleteSessionChunk(cutoff, chunkSize);
            }
            throw new IllegalStateException("simulated failure");
        }
    }
}
