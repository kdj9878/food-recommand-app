package com.recommendfood.backend.searchhistory.internal.repository;

import java.util.List;
import java.util.UUID;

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
}
