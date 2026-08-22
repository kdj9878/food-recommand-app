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

    /**
     * 기준 시각 이후 지정 상태로 끝난 가장 최근 집계 실행을 조회한다.
     *
     * @param status 집계 실행 상태
     * @param calculatedAt 조회에 포함되는 계산 기준 시작 시각
     * @return 계산 기준 시각이 가장 최근인 실행 결과, 없으면 빈 값
     */
    Optional<FoodSearchPreferenceAggregationRun>
            findFirstByStatusAndCalculatedAtGreaterThanEqualOrderByCalculatedAtDesc(
                    FoodSearchPreferenceAggregationRunStatus status,
                    Instant calculatedAt
            );

    /**
     * 정책 버전과 상태가 일치하고 기준 시각 이후에 계산된 집계 실행이 있는지 확인한다.
     *
     * @param policyVersion 점수 정책 버전
     * @param status 집계 실행 상태
     * @param calculatedAt 조회에 포함되는 계산 기준 시작 시각
     * @return 조건에 맞는 집계 실행이 있으면 {@code true}
     */
    boolean existsByPolicyVersionAndStatusAndCalculatedAtGreaterThanEqual(
            String policyVersion,
            FoodSearchPreferenceAggregationRunStatus status,
            Instant calculatedAt
    );
}
