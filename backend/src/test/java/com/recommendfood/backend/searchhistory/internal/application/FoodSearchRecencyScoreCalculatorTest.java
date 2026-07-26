package com.recommendfood.backend.searchhistory.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.recommendfood.backend.searchhistory.internal.domain.FoodSearchPreferenceType;

class FoodSearchRecencyScoreCalculatorTest {

    private static final Instant CALCULATED_AT = Instant.parse("2026-07-26T12:00:00Z");

    private final FoodSearchRecencyScoreCalculator calculator =
            new FoodSearchRecencyScoreCalculator(properties());

    @DisplayName("검색 당일에는 조건별 기본 점수를 그대로 반환한다")
    @MethodSource("baseScores")
    @ParameterizedTest
    void returnsBaseScoreForCurrentSearch(
            FoodSearchPreferenceType preferenceType,
            String expectedScore
    ) {
        BigDecimal score = calculator.calculateContribution(
                preferenceType,
                CALCULATED_AT,
                CALCULATED_AT
        );

        assertThat(score).isEqualByComparingTo(expectedScore);
    }

    @DisplayName("30일마다 검색 기여 점수가 절반으로 감소한다")
    @MethodSource("halfLifeScores")
    @ParameterizedTest
    void appliesThirtyDayHalfLife(long elapsedDays, String expectedScore) {
        BigDecimal score = calculator.calculateContribution(
                FoodSearchPreferenceType.CUISINE_TYPE,
                CALCULATED_AT.minus(Duration.ofDays(elapsedDays)),
                CALCULATED_AT
        );

        assertThat(score).isEqualByComparingTo(expectedScore);
    }

    @DisplayName("주입된 설정의 기본 점수와 반감기 및 조회 기간을 사용한다")
    @Test
    void usesInjectedScoringProperties() {
        FoodSearchRecencyScoreCalculator configuredCalculator =
                new FoodSearchRecencyScoreCalculator(new FoodSearchScoringProperties(
                        new BigDecimal("8.0"),
                        new BigDecimal("6.0"),
                        new BigDecimal("4.0"),
                        new BigDecimal("2.0"),
                        Duration.ofDays(10),
                        Duration.ofDays(20),
                        "custom-v1"
                ));

        BigDecimal halfLifeScore = configuredCalculator.calculateContribution(
                FoodSearchPreferenceType.FOOD,
                CALCULATED_AT.minus(Duration.ofDays(10)),
                CALCULATED_AT
        );
        BigDecimal expiredScore = configuredCalculator.calculateContribution(
                FoodSearchPreferenceType.TAG,
                CALCULATED_AT.minus(Duration.ofDays(20)).minusNanos(1),
                CALCULATED_AT
        );

        assertThat(halfLifeScore).isEqualByComparingTo("4.0");
        assertThat(expiredScore).isZero();
    }

    @DisplayName("경과 일수는 24시간 단위 실수로 계산한다")
    @Test
    void appliesFractionalElapsedDays() {
        BigDecimal score = calculator.calculateContribution(
                FoodSearchPreferenceType.FOOD,
                CALCULATED_AT.minus(Duration.ofHours(12)),
                CALCULATED_AT
        );
        double expected = 4.0 * Math.pow(0.5, 0.5 / 30.0);

        assertThat(score.doubleValue()).isCloseTo(expected, withinTolerance());
    }

    @DisplayName("90일이 지난 검색은 점수에 반영하지 않는다")
    @Test
    void excludesSearchOlderThanNinetyDays() {
        BigDecimal score = calculator.calculateContribution(
                FoodSearchPreferenceType.TAG,
                CALCULATED_AT.minus(Duration.ofDays(90)).minusNanos(1),
                CALCULATED_AT
        );

        assertThat(score).isZero();
    }

    @DisplayName("미래 검색 시각은 경과 0일로 보정한다")
    @Test
    void clampsFutureSearchToCurrentTime() {
        BigDecimal score = calculator.calculateContribution(
                FoodSearchPreferenceType.CATEGORY,
                CALCULATED_AT.plus(Duration.ofDays(1)),
                CALCULATED_AT
        );

        assertThat(score).isEqualByComparingTo("2.0");
    }

    @DisplayName("점수 계산 필수 값은 null일 수 없다")
    @Test
    void rejectsNullRequiredValues() {
        assertThatNullPointerException()
                .isThrownBy(() -> calculator.calculateContribution(
                        null,
                        CALCULATED_AT,
                        CALCULATED_AT
                ))
                .withMessage("검색 선호 조건 종류가 필요합니다.");
        assertThatNullPointerException()
                .isThrownBy(() -> calculator.calculateContribution(
                        FoodSearchPreferenceType.TAG,
                        null,
                        CALCULATED_AT
                ))
                .withMessage("검색 시각이 필요합니다.");
        assertThatNullPointerException()
                .isThrownBy(() -> calculator.calculateContribution(
                        FoodSearchPreferenceType.TAG,
                        CALCULATED_AT,
                        null
                ))
                .withMessage("점수 계산 기준 시각이 필요합니다.");
    }

    private static Stream<Arguments> baseScores() {
        return Stream.of(
                Arguments.of(FoodSearchPreferenceType.FOOD, "4.0"),
                Arguments.of(FoodSearchPreferenceType.CUISINE_TYPE, "3.0"),
                Arguments.of(FoodSearchPreferenceType.CATEGORY, "2.0"),
                Arguments.of(FoodSearchPreferenceType.TAG, "1.0")
        );
    }

    private static Stream<Arguments> halfLifeScores() {
        return Stream.of(
                Arguments.of(30, "1.5"),
                Arguments.of(60, "0.75"),
                Arguments.of(90, "0.375")
        );
    }

    private static org.assertj.core.data.Offset<Double> withinTolerance() {
        return org.assertj.core.data.Offset.offset(1.0e-12);
    }

    private static FoodSearchScoringProperties properties() {
        return new FoodSearchScoringProperties(
                new BigDecimal("4.0"),
                new BigDecimal("3.0"),
                new BigDecimal("2.0"),
                new BigDecimal("1.0"),
                Duration.ofDays(30),
                Duration.ofDays(90),
                "v1"
        );
    }
}
