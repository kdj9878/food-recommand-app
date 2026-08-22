package com.recommendfood.batch.config;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FoodSearchRepeatDecayPropertiesTest {

    @DisplayName("반복 검색 감쇠율은 0보다 크고 1 이하여야 한다")
    @Test
    void validatesDecayRate() {
        assertThatThrownBy(() -> new FoodSearchRepeatDecayProperties(
                Duration.ofDays(1),
                BigDecimal.ZERO
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FoodSearchRepeatDecayProperties(
                Duration.ofDays(1),
                new BigDecimal("1.1")
        )).isInstanceOf(IllegalArgumentException.class);
    }

    @DisplayName("반복 검색 감쇠 시간 창은 0보다 커야 한다")
    @Test
    void validatesDecayWindow() {
        assertThatThrownBy(() -> new FoodSearchRepeatDecayProperties(
                Duration.ZERO,
                new BigDecimal("0.5")
        )).isInstanceOf(IllegalArgumentException.class);
    }
}
