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
