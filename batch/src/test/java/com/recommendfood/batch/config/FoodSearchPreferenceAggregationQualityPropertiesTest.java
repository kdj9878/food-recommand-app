package com.recommendfood.batch.config;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FoodSearchPreferenceAggregationQualityPropertiesTest {

    @DisplayName("최소 회원 집계 비율은 0 이상 1 이하여야 한다")
    @Test
    void rejectsOutOfRangeCoverage() {
        assertThatThrownBy(() -> properties(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> properties(new BigDecimal("-0.1")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> properties(new BigDecimal("1.1")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private FoodSearchPreferenceAggregationQualityProperties properties(
            BigDecimal coverage
    ) {
        return new FoodSearchPreferenceAggregationQualityProperties(
                true,
                coverage,
                false
        );
    }
}
