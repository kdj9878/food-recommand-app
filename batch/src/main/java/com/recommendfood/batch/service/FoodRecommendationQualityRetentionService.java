package com.recommendfood.batch.service;

import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.recommendfood.batch.config.FoodRecommendationQualityRetentionProperties;
import com.recommendfood.batch.config.FoodSearchPreferenceAggregationProperties;

/**
 * 활성·롤백 정책을 제외한 만료 추천 품질 집계를 정리한다.
 */
@Service
public class FoodRecommendationQualityRetentionService {

    private static final Logger log = LoggerFactory.getLogger(
            FoodRecommendationQualityRetentionService.class
    );

    private final FoodRecommendationQualityRetentionProperties properties;
    private final FoodSearchPreferenceAggregationProperties aggregationProperties;
    private final FoodRecommendationQualityRetentionChunkService chunkService;
    private final FoodSearchDataLifecycleMetrics metrics;
    private final FoodSearchDataLifecycleBacklogService backlogService;

    public FoodRecommendationQualityRetentionService(
            FoodRecommendationQualityRetentionProperties properties,
            FoodSearchPreferenceAggregationProperties aggregationProperties,
            FoodRecommendationQualityRetentionChunkService chunkService,
            FoodSearchDataLifecycleMetrics metrics,
            FoodSearchDataLifecycleBacklogService backlogService
    ) {
        this.properties = properties;
        this.aggregationProperties = aggregationProperties;
        this.chunkService = chunkService;
        this.metrics = metrics;
        this.backlogService = backlogService;
    }

    public int retain(LocalDate requestedDate) {
        long startedAtNanos = System.nanoTime();
        try {
            return retain(requestedDate, startedAtNanos);
        } catch (RuntimeException exception) {
            metrics.recordQualityFailure(startedAtNanos);
            throw exception;
        }
    }

    /**
     * 활성·롤백 정책을 보호하면서 만료된 추천 품질 집계를 삭제한다.
     *
     * @param requestedDate 보존 작업 요청 일자
     * @param startedAtNanos 처리를 시작한 단조 시계 시각
     * @return 전체 삭제 행 수
     */
    private int retain(LocalDate requestedDate, long startedAtNanos) {
        LocalDate cutoff = requestedDate.minus(properties.retentionPeriod());
        LinkedHashSet<String> protectedVersions = new LinkedHashSet<>(
                properties.protectedPolicyVersions()
        );
        protectedVersions.add(aggregationProperties.policyVersion());
        List<String> versions = List.copyOf(protectedVersions);
        metrics.recordQualityBacklog(backlogService.quality(cutoff, versions));

        int total = 0;
        int deleted;
        do {
            deleted = chunkService.deleteChunk(
                    cutoff,
                    versions,
                    properties.deleteChunkSize()
            );
            total += deleted;
        } while (deleted == properties.deleteChunkSize());
        log.info(
                "추천 품질 집계 보존 작업을 완료했습니다. cutoff={}, deletedCount={}",
                cutoff,
                total
        );
        metrics.recordQualitySuccess(startedAtNanos, total);
        metrics.recordQualityBacklog(backlogService.quality(cutoff, versions));
        return total;
    }
}
