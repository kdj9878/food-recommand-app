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
 *
 * <p>설정에 명시된 롤백 보호 정책과 현재 활성 집계 정책을 중복 없이 보호한다. 삭제는
 * {@link FoodRecommendationQualityRetentionChunkService}의 독립 트랜잭션 단위로 반복되므로,
 * 후속 chunk가 실패해도 앞서 커밋된 삭제 결과는 유지된다.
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

    /**
     * 추천 품질 집계 보존 작업에 필요한 설정과 협력 객체를 구성한다.
     *
     * @param properties 추천 품질 보존 기간, 보호 정책과 삭제 chunk 설정
     * @param aggregationProperties 현재 활성 검색 선호도 집계 정책 설정
     * @param chunkService 추천 품질 집계 chunk 삭제 서비스
     * @param metrics 데이터 수명 주기 관측 지표
     * @param backlogService 삭제 대상 backlog 조회 서비스
     */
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

    /**
     * 요청 일자를 기준으로 보존 기간이 지난 추천 품질 집계를 삭제한다.
     *
     * <p>기준 일자와 같은 집계는 보존하며, 설정된 롤백 정책과 현재 활성 정책 버전의 집계는
     * 일자와 관계없이 삭제하지 않는다. 처리 중 실패하면 실패 지표를 기록하고 예외를 다시 전달한다.
     *
     * @param requestedDate 보존 기간의 기준이 되는 작업 요청 일자
     * @return 모든 독립 트랜잭션에서 삭제한 집계 행 수의 합계
     */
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
