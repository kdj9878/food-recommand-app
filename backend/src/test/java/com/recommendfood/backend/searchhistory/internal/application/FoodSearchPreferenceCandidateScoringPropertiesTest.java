package com.recommendfood.backend.searchhistory.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FoodSearchPreferenceCandidateScoringPropertiesTest {

    @DisplayName("음수가 아니고 합계가 1인 후보 점수 가중치를 허용한다")
    @Test
    void acceptsValidWeights() {
        var properties = properties("0.1", "0.4", "0.3", "0.2");

        assertThat(properties.foodWeight()).isEqualByComparingTo("0.1");
        assertThat(properties.cuisineTypeWeight()).isEqualByComparingTo("0.4");
        assertThat(properties.categoryWeight()).isEqualByComparingTo("0.3");
        assertThat(properties.tagWeight()).isEqualByComparingTo("0.2");
    }

    @DisplayName("후보 점수 가중치가 없거나 음수이면 거부한다")
    @Test
    void rejectsMissingOrNegativeWeight() {
        assertThatThrownBy(() -> new FoodSearchPreferenceCandidateScoringProperties(
                null,
                new BigDecimal("0.4"),
                new BigDecimal("0.3"),
                new BigDecimal("0.3")
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("음식 선호도 가중치는 0 이상이어야 합니다.");

        assertThatThrownBy(() -> properties("-0.1", "0.5", "0.3", "0.3"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("음식 선호도 가중치는 0 이상이어야 합니다.");
    }

    @DisplayName("후보 점수 가중치 합계가 1이 아니면 거부한다")
    @Test
    void rejectsInvalidWeightSum() {
        assertThatThrownBy(() -> properties("0.1", "0.4", "0.3", "0.3"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("검색 선호도 후보 점수 가중치 합계는 1이어야 합니다.");
    }

    private FoodSearchPreferenceCandidateScoringProperties properties(
            String foodWeight,
            String cuisineTypeWeight,
            String categoryWeight,
            String tagWeight
    ) {
        return new FoodSearchPreferenceCandidateScoringProperties(
                new BigDecimal(foodWeight),
                new BigDecimal(cuisineTypeWeight),
                new BigDecimal(categoryWeight),
                new BigDecimal(tagWeight)
        );
    }
}
