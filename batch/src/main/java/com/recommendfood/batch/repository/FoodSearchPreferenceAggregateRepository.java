package com.recommendfood.batch.repository;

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
}
