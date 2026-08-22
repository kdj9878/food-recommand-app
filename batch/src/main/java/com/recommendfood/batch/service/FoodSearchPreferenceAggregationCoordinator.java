package com.recommendfood.batch.service;

import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.recommendfood.batch.config.FoodSearchPreferenceAggregationProperties;

/**
 * 회원 검색 선호도 집계 커밋 후 Redis 캐시 무효화를 조정한다.
 */
@Service
public class FoodSearchPreferenceAggregationCoordinator {

    private static final Logger log =
            LoggerFactory.getLogger(FoodSearchPreferenceAggregationCoordinator.class);

    private final FoodSearchPreferenceAggregationService aggregationService;
    private final FoodSearchPreferenceCacheInvalidator cacheInvalidator;
    private final FoodSearchPreferenceAggregationProperties properties;

    /**
     * 검색 선호도 집계 조정 서비스를 생성한다.
     *
     * @param aggregationService 독립 트랜잭션 회원 집계 서비스
     * @param cacheInvalidator Redis 캐시 무효화 컴포넌트
     * @param properties 집계 점수 정책 설정
     */
    public FoodSearchPreferenceAggregationCoordinator(
            FoodSearchPreferenceAggregationService aggregationService,
            FoodSearchPreferenceCacheInvalidator cacheInvalidator,
            FoodSearchPreferenceAggregationProperties properties
    ) {
        this.aggregationService = aggregationService;
        this.cacheInvalidator = cacheInvalidator;
        this.properties = properties;
    }

    /**
     * 회원 집계를 커밋한 뒤 동일 정책 버전의 Redis 캐시를 제거한다.
     *
     * <p>Redis 장애는 기준 데이터인 DB 집계 결과를 실패로 바꾸지 않는다. 캐시 삭제에
     * 실패하면 경고를 남기고 기존 TTL 또는 다음 배치의 무효화에 맡긴다.</p>
     *
     * @param memberId 집계 대상 회원 식별자
     * @param calculatedAt 집계 계산 기준 시각
     * @return 저장한 조건별 집계 결과 개수
     */
    public int aggregateAndInvalidate(UUID memberId, Instant calculatedAt) {
        int aggregateCount = aggregationService.aggregate(memberId, calculatedAt);
        try {
            cacheInvalidator.invalidate(memberId, properties.policyVersion());
        } catch (RuntimeException exception) {
            log.warn(
                    "검색 선호도 집계 후 Redis 캐시 무효화에 실패했습니다. "
                            + "policyVersion={}, reason={}",
                    properties.policyVersion(),
                    exception.getClass().getSimpleName()
            );
        }
        return aggregateCount;
    }
}
