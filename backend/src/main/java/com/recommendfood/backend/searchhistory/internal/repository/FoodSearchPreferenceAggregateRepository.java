package com.recommendfood.backend.searchhistory.internal.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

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
}
