package com.recommendfood.batch.config;

import java.math.BigDecimal;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 검색 선호도 집계 Job의 산출물 품질 검증 설정이다.
 *
 * @param enabled Job 완료 후 품질 검증 여부
 * @param minimumMemberCoverage 집계 대상 회원 대비 결과 보유 회원의 최소 비율
 * @param failOnViolation 품질 기준 미달 시 Job을 실패시킬지 여부
 */
@ConfigurationProperties(prefix = "food-search.preference-aggregation.quality")
public record FoodSearchPreferenceAggregationQualityProperties(
        boolean enabled,
        BigDecimal minimumMemberCoverage,
        boolean failOnViolation
) {

    /**
     * 회원 집계 비율이 0 이상 1 이하인지 검증한다.
     */
    public FoodSearchPreferenceAggregationQualityProperties {
        if (minimumMemberCoverage == null
                || minimumMemberCoverage.compareTo(BigDecimal.ZERO) < 0
                || minimumMemberCoverage.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException(
                    "검색 선호도 집계 최소 회원 비율은 0 이상 1 이하여야 합니다."
            );
        }
    }
}
