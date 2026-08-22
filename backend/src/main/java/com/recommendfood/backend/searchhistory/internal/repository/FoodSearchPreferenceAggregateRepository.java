package com.recommendfood.backend.searchhistory.internal.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.Repository;

import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceAggregate;

/**
 * 배치가 생성한 회원의 검색 선호도 집계 결과를 읽기 전용으로 조회한다.
 */
public interface FoodSearchPreferenceAggregateRepository
        extends Repository<FoodSearchPreferenceAggregate, UUID> {

    /**
     * 회원과 점수 정책 버전에 해당하는 모든 조건별 집계 결과를 조회한다.
     *
     * @param memberId 조회할 회원 식별자
     * @param policyVersion 점수 정책 버전
     * @return 조건별 검색 선호도 집계 결과
     */
    List<FoodSearchPreferenceAggregate> findAllByMemberIdAndPolicyVersion(
            UUID memberId,
            String policyVersion
    );

    /**
     * 정책 버전으로 집계된 서로 다른 회원 수를 조회한다.
     *
     * @param policyVersion 점수 정책 버전
     * @return 해당 정책 버전의 집계 회원 수
     */
    @Query("""
            select count(distinct aggregate.memberId)
            from FoodSearchPreferenceAggregate aggregate
            where aggregate.policyVersion = :policyVersion
            """)
    long countMembersByPolicyVersion(@Param("policyVersion") String policyVersion);

    /**
     * 정책 버전 집계 결과 중 가장 최근 계산 시각을 조회한다.
     *
     * @param policyVersion 점수 정책 버전
     * @return 최신 계산 시각, 집계 결과가 없으면 빈 값
     */
    @Query("""
            select max(aggregate.calculatedAt)
            from FoodSearchPreferenceAggregate aggregate
            where aggregate.policyVersion = :policyVersion
            """)
    Optional<Instant> findLatestCalculatedAtByPolicyVersion(
            @Param("policyVersion") String policyVersion
    );
}
