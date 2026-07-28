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

    public FoodSearchHistoryRetentionService(
            FoodSearchHistoryRetentionProperties properties,
            FoodSearchPreferenceAggregationProperties aggregationProperties,
            FoodSearchPreferenceAggregationRunRepository runRepository,
            FoodSearchHistoryRetentionChunkService chunkService
    ) {
        this.properties = properties;
        this.aggregationProperties = aggregationProperties;
        this.runRepository = runRepository;
        this.chunkService = chunkService;
    }

    public Result retain(Instant requestedAt) {
        Instant cutoff = requestedAt.minus(properties.retentionPeriod());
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
        return new Result(cutoff, exposures, selections, sessions, false);
    }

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
