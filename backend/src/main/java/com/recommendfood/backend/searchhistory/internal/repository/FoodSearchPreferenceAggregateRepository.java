package com.recommendfood.backend.searchhistory.internal.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.recommendfood.backend.searchhistory.internal.domain.FoodSearchPreferenceAggregate;

/**
 * 회원의 검색 선호도 집계 결과를 저장하고 조회한다.
 */
public interface FoodSearchPreferenceAggregateRepository
        extends JpaRepository<FoodSearchPreferenceAggregate, UUID> {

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
     * 회원과 정책 버전의 이전 집계 결과를 일괄 삭제한다.
     *
     * <p>새 집계 결과 저장 전에 즉시 실행하여 동일한 유일 키의 삽입과 충돌하지 않도록 한다.</p>
     *
     * @param memberId 집계 대상 회원 식별자
     * @param policyVersion 교체할 점수 정책 버전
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
}
