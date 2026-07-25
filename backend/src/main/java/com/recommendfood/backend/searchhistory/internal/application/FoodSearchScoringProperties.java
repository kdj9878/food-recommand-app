package com.recommendfood.backend.searchhistory.internal.application;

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
 */
@ConfigurationProperties(prefix = "app.search-history.scoring")
public record FoodSearchScoringProperties(
        BigDecimal foodBaseScore,
        BigDecimal cuisineTypeBaseScore,
        BigDecimal categoryBaseScore,
        BigDecimal tagBaseScore,
        Duration halfLife,
        Duration lookbackPeriod
) {

    /**
     * 설정 객체가 최초 생성될 때 점수와 기간 설정을 검증한다.
     *
     * @throws IllegalArgumentException 기본 점수가 0 이하이거나, 기간이 0 이하이거나,
     *                                  조회 기간이 반감기보다 짧은 경우
     */
    public FoodSearchScoringProperties {
        requirePositiveScore(foodBaseScore, "음식명 직접 검색 기본 점수");
        requirePositiveScore(cuisineTypeBaseScore, "요리 유형 기본 점수");
        requirePositiveScore(categoryBaseScore, "카테고리 기본 점수");
        requirePositiveScore(tagBaseScore, "태그 기본 점수");
        requirePositiveDuration(halfLife, "검색 점수 반감기");
        requirePositiveDuration(lookbackPeriod, "검색 점수 조회 기간");
        if (lookbackPeriod.compareTo(halfLife) < 0) {
            throw new IllegalArgumentException(
                    "검색 점수 조회 기간은 반감기보다 짧을 수 없습니다."
            );
        }
    }

    /**
     * 기본 점수가 존재하고 0보다 큰지 검증한다.
     *
     * @param score 검증할 기본 점수
     * @param fieldName 오류 메시지에 사용할 설정 항목명
     * @throws IllegalArgumentException 점수가 없거나 0 이하인 경우
     */
    private static void requirePositiveScore(BigDecimal score, String fieldName) {
        if (score == null || score.signum() <= 0) {
            throw new IllegalArgumentException(fieldName + "는 0보다 커야 합니다.");
        }
    }

    /**
     * 기간이 존재하고 0보다 긴지 검증한다.
     *
     * @param duration 검증할 기간
     * @param fieldName 오류 메시지에 사용할 설정 항목명
     * @throws IllegalArgumentException 기간이 없거나 0 이하인 경우
     */
    private static void requirePositiveDuration(Duration duration, String fieldName) {
        if (duration == null || duration.isZero() || duration.isNegative()) {
            throw new IllegalArgumentException(fieldName + "은(는) 0보다 길어야 합니다.");
        }
    }
}
