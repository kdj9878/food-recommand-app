package com.recommendfood.backend.searchhistory.internal.application;

import java.time.Instant;

/**
 * 회원별 검색 선호도 집계 실행 결과이다.
 *
 * @param processedSessionCount 집계에 읽은 검색 세션 개수
 * @param aggregateCount 저장한 조건별 집계 결과 개수
 * @param calculatedAt 점수 계산 기준 시각
 * @param policyVersion 적용한 점수 정책 버전
 */
public record FoodSearchPreferenceAggregationResult(
        int processedSessionCount,
        int aggregateCount,
        Instant calculatedAt,
        String policyVersion
) {
}
