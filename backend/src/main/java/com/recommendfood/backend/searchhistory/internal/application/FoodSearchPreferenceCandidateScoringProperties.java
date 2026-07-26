package com.recommendfood.backend.searchhistory.internal.application;

import java.math.BigDecimal;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 검색 선호도와 음식 후보 속성을 결합하는 가중치 설정이다.
 *
 * @param foodWeight 음식 직접 검색 선호도 가중치
 * @param cuisineTypeWeight 요리 유형 선호도 가중치
 * @param categoryWeight 카테고리 선호도 가중치
 * @param tagWeight 태그 선호도 가중치
 */
@ConfigurationProperties(prefix = "app.search-history.candidate-scoring")
public record FoodSearchPreferenceCandidateScoringProperties(
        BigDecimal foodWeight,
        BigDecimal cuisineTypeWeight,
        BigDecimal categoryWeight,
        BigDecimal tagWeight
) {

    /**
     * 조건별 가중치에 요구되는 합계이다.
     */
    private static final BigDecimal EXPECTED_WEIGHT_SUM = BigDecimal.ONE;

    /**
     * 모든 가중치가 음수가 아니며 합계가 1인지 검증한다.
     *
     * @throws IllegalArgumentException 가중치가 없거나 음수이거나 합계가 1이 아닌 경우
     */
    public FoodSearchPreferenceCandidateScoringProperties {
        requireNonNegative(foodWeight, "음식 선호도 가중치");
        requireNonNegative(cuisineTypeWeight, "요리 유형 선호도 가중치");
        requireNonNegative(categoryWeight, "카테고리 선호도 가중치");
        requireNonNegative(tagWeight, "태그 선호도 가중치");

        BigDecimal weightSum = foodWeight
                .add(cuisineTypeWeight)
                .add(categoryWeight)
                .add(tagWeight);
        if (weightSum.compareTo(EXPECTED_WEIGHT_SUM) != 0) {
            throw new IllegalArgumentException("검색 선호도 후보 점수 가중치 합계는 1이어야 합니다.");
        }
    }

    /**
     * 단일 후보 점수 가중치가 존재하며 음수가 아닌지 검증한다.
     *
     * @param weight 검증할 가중치
     * @param name 예외 메시지에 사용할 설정 이름
     * @throws IllegalArgumentException 가중치가 {@code null}이거나 음수인 경우
     */
    private static void requireNonNegative(BigDecimal weight, String name) {
        if (weight == null || weight.signum() < 0) {
            throw new IllegalArgumentException(name + "는 0 이상이어야 합니다.");
        }
    }
}
