package com.recommendfood.backend.searchhistory.internal.application;

import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.backend.searchhistory.internal.repository.FoodSearchPreferenceAggregateRepository;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceAggregate;

/**
 * 회원의 검색 선호도 집계 결과를 Redis 우선으로 조회한다.
 */
@Service
public class FoodSearchPreferenceQueryService {

    private static final Logger log =
            LoggerFactory.getLogger(FoodSearchPreferenceQueryService.class);

    private final FoodSearchPreferenceCache cache;
    private final FoodSearchPreferenceAggregateRepository repository;
    private final FoodSearchPreferenceCacheProperties properties;
    private final FoodSearchPreferenceCacheMetrics metrics;

    /**
     * 검색 선호도 조회 서비스를 생성한다.
     *
     * @param cache 검색 선호도 캐시
     * @param repository 영속화된 집계 결과의 읽기 전용 저장소
     * @param properties 캐시 정책 설정
     * @param metrics 검색 선호도 캐시 운영 지표
     */
    public FoodSearchPreferenceQueryService(
            FoodSearchPreferenceCache cache,
            FoodSearchPreferenceAggregateRepository repository,
            FoodSearchPreferenceCacheProperties properties,
            FoodSearchPreferenceCacheMetrics metrics
    ) {
        this.cache = cache;
        this.repository = repository;
        this.properties = properties;
        this.metrics = metrics;
    }

    /**
     * 회원과 점수 정책 버전에 해당하는 검색 선호도를 조회한다.
     *
     * <p>Redis에 값이 있으면 DB에 접근하지 않는다. 캐시 miss 또는 Redis 장애 시 DB에서
     * 집계 결과를 조회하고, Redis 저장 실패는 조회 결과에 영향을 주지 않는다.</p>
     *
     * @param memberId 회원 식별자
     * @param policyVersion 점수 정책 버전
     * @return 조건별 검색 선호도 목록
     */
    @Transactional(readOnly = true)
    public List<FoodSearchPreference> findPreferences(UUID memberId, String policyVersion) {
        try {
            var cached = cache.find(memberId, policyVersion);
            if (cached.isPresent()) {
                metrics.recordHit();
                return cached.get();
            }
            metrics.recordMiss();
        } catch (RuntimeException exception) {
            metrics.recordReadFailure();
            log.warn("Redis 검색 선호도 조회에 실패하여 DB 조회로 대체합니다.", exception);
        }

        List<FoodSearchPreference> preferences = repository
                .findAllByMemberIdAndPolicyVersion(memberId, policyVersion)
                .stream()
                .map(FoodSearchPreferenceQueryService::toPreference)
                .toList();

        try {
            cache.put(memberId, policyVersion, preferences, properties.ttl());
        } catch (RuntimeException exception) {
            metrics.recordWriteFailure();
            log.warn("Redis 검색 선호도 저장에 실패했습니다.", exception);
        }
        return preferences;
    }

    /**
     * 영속화된 집계 엔티티를 캐시 및 점수 계산용 검색 선호도로 변환한다.
     *
     * @param aggregate 변환할 검색 선호도 집계 엔티티
     * @return 엔티티 식별자와 정책 버전을 제외한 검색 선호도 조회 결과
     */
    private static FoodSearchPreference toPreference(FoodSearchPreferenceAggregate aggregate) {
        return new FoodSearchPreference(
                aggregate.getPreferenceType(),
                aggregate.getPreferenceKey(),
                aggregate.getScore(),
                aggregate.getCalculatedAt()
        );
    }
}
