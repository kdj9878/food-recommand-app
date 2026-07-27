package com.recommendfood.backend.searchhistory.internal.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FoodRecentSelectionPenaltyCalculatorTest {

    private static final Instant NOW = Instant.parse("2026-07-26T12:00:00Z");

    FoodRecentSelectionPenaltyCalculator calculator;

    @BeforeEach
    void setUp() {
        calculator = new FoodRecentSelectionPenaltyCalculator(
                properties(),
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    @DisplayName("선택 이력이 없으면 감점하지 않는다")
    @Test
    void returnsZeroWithoutSelectionHistory() {
        assertThat(calculator.calculate(null)).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @DisplayName("1일 이내 선택에는 10점을 감점한다")
    @Test
    void appliesRecentPenaltyIncludingBoundary() {
        assertThat(calculator.calculate(NOW.minus(Duration.ofDays(1))))
                .isEqualByComparingTo("10.0");
    }

    @DisplayName("1일 초과 7일 이내 선택에는 5점을 감점한다")
    @Test
    void appliesShortTermPenaltyIncludingBoundary() {
        assertThat(calculator.calculate(NOW.minus(Duration.ofDays(1)).minusMillis(1)))
                .isEqualByComparingTo("5.0");
        assertThat(calculator.calculate(NOW.minus(Duration.ofDays(7))))
                .isEqualByComparingTo("5.0");
    }

    @DisplayName("7일 초과 30일 이내 선택에는 2점을 감점한다")
    @Test
    void appliesLongTermPenaltyIncludingBoundary() {
        assertThat(calculator.calculate(NOW.minus(Duration.ofDays(7)).minusMillis(1)))
                .isEqualByComparingTo("2.0");
        assertThat(calculator.calculate(NOW.minus(Duration.ofDays(30))))
                .isEqualByComparingTo("2.0");
    }

    @DisplayName("30일을 초과한 선택에는 감점하지 않는다")
    @Test
    void returnsZeroAfterLongTermThreshold() {
        assertThat(calculator.calculate(NOW.minus(Duration.ofDays(30)).minusMillis(1)))
                .isEqualByComparingTo(BigDecimal.ZERO);
    }

    @DisplayName("미래 선택 시각은 현재 선택으로 보정한다")
    @Test
    void clampsFutureSelectionToCurrentTime() {
        assertThat(calculator.calculate(NOW.plusSeconds(1)))
                .isEqualByComparingTo("10.0");
    }

    private FoodRecentSelectionPenaltyProperties properties() {
        return new FoodRecentSelectionPenaltyProperties(
                Duration.ofDays(1),
                Duration.ofDays(7),
                Duration.ofDays(30),
                new BigDecimal("10.0"),
                new BigDecimal("5.0"),
                new BigDecimal("2.0")
        );
    }
}
