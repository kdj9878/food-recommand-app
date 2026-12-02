package com.recommendfood.batch.service;

import java.util.UUID;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.batch.config.FoodSearchPreferenceAggregationProperties;
import com.recommendfood.batch.config.HistoryUsageConsentBatchProperties;
import com.recommendfood.batch.repository.FoodSearchPreferenceAggregateRepository;

/**
 * 미동의 회원에게 남은 검색 선호도 집계와 Redis 캐시를 배치 시작 전에 정리한다.
 */
@Service
public class FoodSearchPreferenceConsentCleanupService {

    private static final Logger log = LoggerFactory.getLogger(
            FoodSearchPreferenceConsentCleanupService.class
    );
    private static final String CONSENTED = "CONSENTED";

    private final FoodSearchPreferenceAggregateRepository aggregateRepository;
    private final FoodSearchPreferenceCacheInvalidator cacheInvalidator;
    private final FoodSearchPreferenceAggregationProperties aggregationProperties;
    private final HistoryUsageConsentBatchProperties consentProperties;

    /**
     * 미동의 집계 정리에 필요한 저장소, 캐시, 정책 설정을 구성한다.
     *
     * @param aggregateRepository 검색 선호도 집계 저장소
     * @param cacheInvalidator Redis 검색 선호도 캐시 무효화 컴포넌트
     * @param aggregationProperties 검색 점수 정책 설정
     * @param consentProperties 이력 활용 동의 정책 설정
     */
    public FoodSearchPreferenceConsentCleanupService(
            FoodSearchPreferenceAggregateRepository aggregateRepository,
            FoodSearchPreferenceCacheInvalidator cacheInvalidator,
            FoodSearchPreferenceAggregationProperties aggregationProperties,
            HistoryUsageConsentBatchProperties consentProperties
    ) {
        this.aggregateRepository = aggregateRepository;
        this.cacheInvalidator = cacheInvalidator;
        this.aggregationProperties = aggregationProperties;
        this.consentProperties = consentProperties;
    }

    /**
     * 현재 정책에 동의하지 않은 회원의 모든 점수 정책 집계 결과를 삭제한다.
     *
     * @return 기존 집계를 삭제한 회원 수
     */
    @Transactional
    public int cleanup() {
        var memberIds = aggregateRepository.findNonConsentedAggregatedMemberIds(
                CONSENTED,
                consentProperties.policyVersion()
        );
        for (UUID memberId : memberIds) {
            aggregateRepository.deleteAllAggregationResults(memberId);
            invalidateCache(memberId);
        }
        BatchProcessingRecorder.add(Map.of("cleanedMembers", (long) memberIds.size()));
        return memberIds.size();
    }

    /** Redis 장애가 DB 정리 트랜잭션을 되돌리지 않도록 best-effort로 무효화한다. */
    private void invalidateCache(UUID memberId) {
        try {
            cacheInvalidator.invalidate(
                    memberId,
                    aggregationProperties.policyVersion()
            );
        } catch (RuntimeException exception) {
            log.warn(
                    "미동의 회원 검색 선호도 캐시 삭제에 실패했습니다. reason={}",
                    exception.getClass().getSimpleName()
            );
        }
    }
}
