package com.recommendfood.batch.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceAggregationRun;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceAggregationRunStatus;

/**
 * 검색 선호도 집계 실행 결과 저장소
 */
public interface FoodSearchPreferenceAggregationRunRepository
        extends JpaRepository<FoodSearchPreferenceAggregationRun, UUID> {

    /**
     * 정책 버전과 계산 기준 시각으로 동일한 집계 실행 결과를 조회한다.
     *
     * @param policyVersion 점수 정책 버전
     * @param calculatedAt 집계 계산 기준 시각
     * @return 동일한 집계 실행 결과
     */
    Optional<FoodSearchPreferenceAggregationRun>
            findByPolicyVersionAndCalculatedAt(
                    String policyVersion,
                    Instant calculatedAt
            );

    Optional<FoodSearchPreferenceAggregationRun>
            findFirstByStatusAndCalculatedAtGreaterThanEqualOrderByCalculatedAtDesc(
                    FoodSearchPreferenceAggregationRunStatus status,
                    Instant calculatedAt
            );

    boolean existsByPolicyVersionAndStatusAndCalculatedAtGreaterThanEqual(
            String policyVersion,
            FoodSearchPreferenceAggregationRunStatus status,
            Instant calculatedAt
    );
}
