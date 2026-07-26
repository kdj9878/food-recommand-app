package com.recommendfood.backend.searchhistory.internal.application;

import static java.util.Objects.requireNonNull;

import java.math.BigDecimal;
import java.time.Instant;

import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceType;

/**
 * 추천 계산에 사용할 회원의 검색 선호도 조회 결과이다.
 *
 * @param preferenceType 선호 조건 종류
 * @param preferenceKey 음식 ID 문자열 또는 조건 코드
 * @param score 집계된 선호 점수
 * @param calculatedAt 집계 계산 기준 시각
 */
public record FoodSearchPreference(
        FoodSearchPreferenceType preferenceType,
        String preferenceKey,
        BigDecimal score,
        Instant calculatedAt
) {

    /**
     * 검색 선호도 조회 결과의 필수값을 검증한다.
     *
     * @throws NullPointerException 조건 종류, 조건 키, 점수 또는 계산 기준 시각이
     *                              {@code null}인 경우
     */
    public FoodSearchPreference {
        requireNonNull(preferenceType, "검색 선호 조건 종류가 필요합니다.");
        requireNonNull(preferenceKey, "검색 선호 조건 키가 필요합니다.");
        requireNonNull(score, "검색 선호 점수가 필요합니다.");
        requireNonNull(calculatedAt, "집계 계산 기준 시각이 필요합니다.");
    }
}
