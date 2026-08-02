package com.recommendfood.batch.repository;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceAggregate;

/**
 * 배치의 음식 검색 선호도 집계 결과를 저장한다.
 */
public interface FoodSearchPreferenceAggregateRepository
        extends JpaRepository<FoodSearchPreferenceAggregate, UUID> {

    /**
     * 회원과 정책 버전에 해당하는 이전 집계 결과를 즉시 삭제한다.
     *
     * @param memberId 회원 식별자
     * @param policyVersion 점수 정책 버전
     * @return 삭제한 집계 결과 개수
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            delete from FoodSearchPreferenceAggregate aggregate
            where aggregate.memberId = :memberId
              and aggregate.policyVersion = :policyVersion
            """)
    int deleteAggregationResults(
            @Param("memberId") UUID memberId,
            @Param("policyVersion") String policyVersion
    );

    /**
     * 정책 버전과 계산 시각에 해당하는 집계 결과 보유 회원 수를 조회한다.
     *
     * @param policyVersion 점수 정책 버전
     * @param calculatedAt 집계 계산 기준 시각
     * @return 집계 결과가 하나 이상 존재하는 고유 회원 수
     */
    @Query("""
            select count(distinct aggregate.memberId)
            from FoodSearchPreferenceAggregate aggregate
            where aggregate.policyVersion = :policyVersion
              and aggregate.calculatedAt = :calculatedAt
            """)
    long countAggregatedMembers(
            @Param("policyVersion") String policyVersion,
            @Param("calculatedAt") Instant calculatedAt
    );

    /**
     * 정책 버전과 계산 시각에 해당하는 0 이하 점수 결과 수를 조회한다.
     *
     * @param policyVersion 점수 정책 버전
     * @param calculatedAt 집계 계산 기준 시각
     * @return 품질 기준을 위반한 집계 결과 수
     */
    @Query("""
            select count(aggregate)
            from FoodSearchPreferenceAggregate aggregate
            where aggregate.policyVersion = :policyVersion
              and aggregate.calculatedAt = :calculatedAt
              and aggregate.score <= 0
            """)
    long countInvalidScores(
            @Param("policyVersion") String policyVersion,
            @Param("calculatedAt") Instant calculatedAt
    );
}
