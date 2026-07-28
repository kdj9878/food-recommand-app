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

    public FoodRecommendationQualityRetentionService(
            FoodRecommendationQualityRetentionProperties properties,
            FoodSearchPreferenceAggregationProperties aggregationProperties,
            FoodRecommendationQualityRetentionChunkService chunkService
    ) {
        this.properties = properties;
        this.aggregationProperties = aggregationProperties;
        this.chunkService = chunkService;
    }

    public int retain(LocalDate requestedDate) {
        LocalDate cutoff = requestedDate.minus(properties.retentionPeriod());
        LinkedHashSet<String> protectedVersions = new LinkedHashSet<>(
                properties.protectedPolicyVersions()
        );
        protectedVersions.add(aggregationProperties.policyVersion());
        List<String> versions = List.copyOf(protectedVersions);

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
        return total;
    }
}
