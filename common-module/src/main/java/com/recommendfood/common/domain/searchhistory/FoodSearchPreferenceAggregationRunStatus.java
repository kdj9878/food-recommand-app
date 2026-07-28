package com.recommendfood.common.domain.searchhistory;

/**
 * 검색 선호도 집계 Job 실행 상태
 */
public enum FoodSearchPreferenceAggregationRunStatus {
    COMPLETED,
    FAILED,
    STOPPED,
    UNKNOWN
}
