package com.recommendfood.batch.service;

import java.util.UUID;

/**
 * 배치 집계 완료 후 회원의 검색 선호도 캐시를 무효화한다.
 */
public interface FoodSearchPreferenceCacheInvalidator {

    /**
     * 회원과 점수 정책 버전에 해당하는 캐시를 제거한다.
     *
     * @param memberId 집계를 완료한 회원 식별자
     * @param policyVersion 집계에 사용한 점수 정책 버전
     */
    void invalidate(UUID memberId, String policyVersion);
}
