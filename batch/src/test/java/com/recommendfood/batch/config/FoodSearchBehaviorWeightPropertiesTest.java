package com.recommendfood.batch.config;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FoodSearchBehaviorWeightPropertiesTest {

    @DisplayName("검색 및 추천 선택 행동 점수는 0보다 커야 한다")
    @Test
    void rejectsNonPositiveBehaviorWeights() {
        assertThatThrownBy(() -> new FoodSearchBehaviorWeightProperties(
                BigDecimal.ZERO,
                BigDecimal.ONE
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FoodSearchBehaviorWeightProperties(
                BigDecimal.ONE,
                BigDecimal.ZERO
        )).isInstanceOf(IllegalArgumentException.class);
    }
}
