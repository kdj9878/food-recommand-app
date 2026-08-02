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

    public record Result(
            Instant cutoff,
            int exposureCount,
            int selectionCount,
            int sessionCount,
            boolean skipped
    ) {
    }
}
