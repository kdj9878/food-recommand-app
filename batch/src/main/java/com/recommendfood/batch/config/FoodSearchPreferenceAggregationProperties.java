package com.recommendfood.batch.config;

import static com.recommendfood.common.utils.ValidationUtils.requirePositive;

import java.math.BigDecimal;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 음식 검색 선호도 집계 배치 설정이다.
 *
 * @param enabled 스케줄 실행 여부
 * @param cron 배치 실행 cron
 * @param memberChunkSize 한 chunk에서 처리할 회원 수
 * @param foodBaseScore 음식명 직접 검색 기본 점수
 * @param cuisineTypeBaseScore 요리 유형 기본 점수
 * @param categoryBaseScore 카테고리 기본 점수
 * @param tagBaseScore 태그 기본 점수
 * @param halfLife 검색 점수 반감기
 * @param lookbackPeriod 집계 대상 검색 이력 기간
 * @param policyVersion 점수 정책 버전
 */
@ConfigurationProperties(prefix = "food-search.preference-aggregation")
public record FoodSearchPreferenceAggregationProperties(
        boolean enabled,
        String cron,
        int memberChunkSize,
        BigDecimal foodBaseScore,
        BigDecimal cuisineTypeBaseScore,
        BigDecimal categoryBaseScore,
        BigDecimal tagBaseScore,
        Duration halfLife,
        Duration lookbackPeriod,
        String policyVersion
) {

    /**
     * 집계 배치 설정을 생성하면서 필수값과 값 범위를 검증한다.
     */
    public FoodSearchPreferenceAggregationProperties {
        if (cron == null || cron.isBlank()) {
            throw new IllegalArgumentException("검색 선호도 집계 cron이 필요합니다.");
        }
        if (memberChunkSize <= 0) {
            throw new IllegalArgumentException(
                    "검색 선호도 회원 chunk 크기는 0보다 커야 합니다."
            );
        }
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
        cron = cron.strip();
        policyVersion = policyVersion.strip();
        if (policyVersion.length() > 30) {
            throw new IllegalArgumentException(
                    "검색 점수 정책 버전은 30자를 초과할 수 없습니다."
            );
        }
    }
}
