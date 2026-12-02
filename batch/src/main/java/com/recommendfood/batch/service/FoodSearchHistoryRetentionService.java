package com.recommendfood.batch.service;

import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.recommendfood.batch.config.FoodSearchHistoryRetentionProperties;
import com.recommendfood.batch.config.FoodSearchPreferenceAggregationProperties;
import com.recommendfood.batch.repository.FoodSearchPreferenceAggregationRunRepository;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceAggregationRunStatus;

/**
 * 집계 완료가 확인된 검색 이력 원본을 보존 기간에 따라 정리한다.
 *
 * <p>검색 이력이 집계에 반영되기 전에 유실되지 않도록 현재 정책 버전의 완료 기록을 먼저 확인한다.
 * 삭제할 때는 외래 키 의존 관계에 맞춰 추천 노출, 음식 선택, 검색 세션 순서로 처리하며, 각 chunk는
 * {@link FoodSearchHistoryRetentionChunkService}의 독립 트랜잭션에서 커밋된다.
 */
@Service
public class FoodSearchHistoryRetentionService {

    private static final Logger log =
            LoggerFactory.getLogger(FoodSearchHistoryRetentionService.class);

    private final FoodSearchHistoryRetentionProperties properties;
    private final FoodSearchPreferenceAggregationProperties aggregationProperties;
    private final FoodSearchPreferenceAggregationRunRepository runRepository;
    private final FoodSearchHistoryRetentionChunkService chunkService;
    private final FoodSearchDataLifecycleMetrics metrics;
    private final FoodSearchDataLifecycleBacklogService backlogService;

    /**
     * 검색 이력 보존 작업에 필요한 설정과 협력 객체를 구성한다.
     *
     * @param properties 검색 이력 보존 기간과 삭제 chunk 설정
     * @param aggregationProperties 검색 선호도 집계 정책 설정
     * @param runRepository 검색 선호도 집계 실행 기록 저장소
     * @param chunkService 검색 이력 chunk 삭제 서비스
     * @param metrics 데이터 수명 주기 관측 지표
     * @param backlogService 삭제 대상 backlog 조회 서비스
     */
    public FoodSearchHistoryRetentionService(
            FoodSearchHistoryRetentionProperties properties,
            FoodSearchPreferenceAggregationProperties aggregationProperties,
            FoodSearchPreferenceAggregationRunRepository runRepository,
            FoodSearchHistoryRetentionChunkService chunkService,
            FoodSearchDataLifecycleMetrics metrics,
            FoodSearchDataLifecycleBacklogService backlogService
    ) {
        this.properties = properties;
        this.aggregationProperties = aggregationProperties;
        this.runRepository = runRepository;
        this.chunkService = chunkService;
        this.metrics = metrics;
        this.backlogService = backlogService;
    }

    /**
     * 요청 시각을 기준으로 보존 기간이 지난 검색 이력 원본을 삭제한다.
     *
     * <p>현재 집계 정책의 완료 기록이 삭제 경계 이후에 없으면 삭제를 생략한다. 삭제 중 실패하면
     * 실패 지표를 기록하고 예외를 다시 전달하며, 앞서 독립 트랜잭션으로 커밋된 chunk는 유지된다.
     *
     * @param requestedAt 보존 기간의 기준이 되는 작업 요청 시각
     * @return 삭제 경계, 유형별 삭제 행 수와 작업 생략 여부
     */
    public Result retain(Instant requestedAt) {
        long startedAtNanos = System.nanoTime();
        try {
            return retain(requestedAt, startedAtNanos);
        } catch (RuntimeException exception) {
            metrics.recordHistoryFailure(startedAtNanos);
            throw exception;
        }
    }

    /**
     * 집계 완료 여부를 확인하고 만료된 검색 이력 원본을 유형별로 삭제한다.
     *
     * @param requestedAt 보존 작업 요청 시각
     * @param startedAtNanos 처리를 시작한 단조 시계 시각
     * @return 삭제 기준과 유형별 삭제 결과
     */
    private Result retain(Instant requestedAt, long startedAtNanos) {
        Instant cutoff = requestedAt.minus(properties.retentionPeriod());
        metrics.recordHistoryBacklog(backlogService.history(cutoff));
        boolean aggregationCompleted = runRepository
                .existsByPolicyVersionAndStatusAndCalculatedAtGreaterThanEqual(
                        aggregationProperties.policyVersion(),
                        FoodSearchPreferenceAggregationRunStatus.COMPLETED,
                        cutoff
                );
        if (!aggregationCompleted) {
            log.warn(
                    "집계 완료 기록이 없어 검색 이력 원본 삭제를 생략합니다. cutoff={}",
                    cutoff
            );
            metrics.recordHistorySkipped(startedAtNanos);
            BatchProcessingRecorder.skipped("AGGREGATION_NOT_COMPLETED");
            return new Result(cutoff, 0, 0, 0, true);
        }

        int exposures = deleteAll(
                () -> chunkService.deleteExposureChunk(
                        cutoff,
                        properties.deleteChunkSize()
                )
        );
        int selections = deleteAll(
                () -> chunkService.deleteSelectionChunk(
                        cutoff,
                        properties.deleteChunkSize()
                )
        );
        int sessions = deleteAll(
                () -> chunkService.deleteSessionChunk(
                        cutoff,
                        properties.deleteChunkSize()
                )
        );
        log.info(
                "검색 이력 원본 보존 작업을 완료했습니다. cutoff={}, exposureCount={}, selectionCount={}, sessionCount={}",
                cutoff,
                exposures,
                selections,
                sessions
        );
        metrics.recordHistorySuccess(
                startedAtNanos,
                exposures,
                selections,
                sessions
        );
        metrics.recordHistoryBacklog(backlogService.history(cutoff));
        return new Result(cutoff, exposures, selections, sessions, false);
    }

    /**
     * 마지막 chunk가 설정 크기보다 작아질 때까지 삭제를 반복한다.
     *
     * @param deletion 한 chunk를 삭제하는 작업
     * @return 전체 삭제 행 수
     */
    private int deleteAll(ChunkDeletion deletion) {
        int total = 0;
        int deleted;
        do {
            deleted = deletion.delete();
            total += deleted;
        } while (deleted == properties.deleteChunkSize());
        return total;
    }

    @FunctionalInterface
    private interface ChunkDeletion {
        int delete();
    }

    /**
     * 검색 이력 보존 작업의 처리 결과다.
     *
     * @param cutoff 삭제 대상에서 제외되는 보존 경계 시각
     * @param exposureCount 삭제한 추천 노출 이벤트 수
     * @param selectionCount 삭제한 음식 선택 이벤트 수
     * @param sessionCount 삭제한 검색 세션 수
     * @param skipped 집계 완료 기록이 없어 삭제를 생략했는지 여부
     */
    public record Result(
            Instant cutoff,
            int exposureCount,
            int selectionCount,
            int sessionCount,
            boolean skipped
    ) {
    }
}
