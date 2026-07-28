package com.recommendfood.backend.searchhistory.internal.application;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 회원별 검색 선호도 집계 결과를 캐시하는 저장소이다.
 */
public interface FoodSearchPreferenceCache {

    /**
     * 회원과 점수 정책 버전에 해당하는 검색 선호도를 조회한다.
     *
     * @param memberId 회원 식별자
     * @param policyVersion 점수 정책 버전
     * @return 캐시 키가 없으면 빈 Optional, 있으면 캐시된 목록
     */
    Optional<List<FoodSearchPreference>> find(UUID memberId, String policyVersion);

    /**
     * 회원과 점수 정책 버전에 해당하는 검색 선호도를 저장한다.
     *
     * <p>빈 목록도 저장하여 집계 결과가 없는 회원의 반복 DB 조회를 방지한다.</p>
     *
     * @param memberId 회원 식별자
     * @param policyVersion 점수 정책 버전
     * @param preferences 저장할 검색 선호도
     * @param ttl 캐시 유지 시간
     */
    void put(
            UUID memberId,
            String policyVersion,
            List<FoodSearchPreference> preferences,
            Duration ttl
    );

    /**
     * 회원의 모든 정책 버전 검색 선호도 캐시를 제거한다.
     *
     * @param memberId 탈퇴한 회원 식별자
     */
    default void evictMember(UUID memberId) {
    }
}
