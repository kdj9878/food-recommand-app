package com.recommendfood.backend.searchhistory.internal.application;

import static com.recommendfood.common.utils.ValidationUtils.requirePositive;

import java.math.BigDecimal;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 검색 이력 최근성 점수 계산에 사용하는 설정값이다.
 *
 * @param foodBaseScore 음식명 직접 검색의 기본 점수
 * @param cuisineTypeBaseScore 요리 유형의 기본 점수
 * @param categoryBaseScore 카테고리의 기본 점수
 * @param tagBaseScore 태그의 기본 점수
 * @param halfLife 검색 기여 점수가 절반으로 감소하는 기간
 * @param lookbackPeriod 점수 계산에 포함할 최대 검색 경과 기간
 * @param policyVersion 집계 결과를 구분할 점수 정책 버전
 */
@ConfigurationProperties(prefix = "app.search-history.scoring")
public record FoodSearchScoringProperties(
        BigDecimal foodBaseScore,
        BigDecimal cuisineTypeBaseScore,
        BigDecimal categoryBaseScore,
        BigDecimal tagBaseScore,
        Duration halfLife,
        Duration lookbackPeriod,
        String policyVersion
) {

    /**
     * 점수와 기간 설정을 검증한다.
     *
     * @throws IllegalArgumentException 기본 점수 또는 기간이 {@code null}이거나 0 이하이거나,
     *                                  조회 기간이 반감기보다 짧은 경우
     */
    public FoodSearchScoringProperties {
        requirePositive(foodBaseScore, "음식명 직접 검색 기본 점수");
        requirePositive(cuisineTypeBaseScore, "요리 유형 기본 점수");
        requirePositive(categoryBaseScore, "카테고리 기본 점수");
        requirePositive(tagBaseScore, "태그 기본 점수");
        requirePositive(halfLife, "검색 점수 반감기");
        requirePositive(lookbackPeriod, "검색 점수 조회 기간");
        if (lookbackPeriod.compareTo(halfLife) < 0) {
            throw new IllegalArgumentException(
                    "검색 점수 조회 기간은 반감기보다 짧을 수 없습니다."
            );
        }
        if (policyVersion == null || policyVersion.isBlank()) {
            throw new IllegalArgumentException("검색 점수 정책 버전이 필요합니다.");
        }
        policyVersion = policyVersion.strip();
        if (policyVersion.length() > 30) {
            throw new IllegalArgumentException(
                    "검색 점수 정책 버전은 30자를 초과할 수 없습니다."
            );
        }
    }

}
