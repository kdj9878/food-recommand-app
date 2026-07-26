package com.recommendfood.backend.searchhistory.internal.application;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class FoodSearchScoringPropertiesTest {

    @DisplayName("모든 검색 기본 점수는 0보다 커야 한다")
    @MethodSource("invalidBaseScores")
    @ParameterizedTest
    void rejectsInvalidBaseScores(
            BigDecimal foodScore,
            BigDecimal cuisineTypeScore,
            BigDecimal categoryScore,
            BigDecimal tagScore,
            String expectedMessage
    ) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new FoodSearchScoringProperties(
                        foodScore,
                        cuisineTypeScore,
                        categoryScore,
                        tagScore,
                        Duration.ofDays(30),
                        Duration.ofDays(90)
                ))
                .withMessage(expectedMessage);
    }

    @DisplayName("반감기와 조회 기간은 0보다 길어야 한다")
    @MethodSource("invalidDurations")
    @ParameterizedTest
    void rejectsInvalidDurations(
            Duration halfLife,
            Duration lookbackPeriod,
            String expectedMessage
    ) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new FoodSearchScoringProperties(
                        new BigDecimal("4.0"),
                        new BigDecimal("3.0"),
                        new BigDecimal("2.0"),
                        new BigDecimal("1.0"),
                        halfLife,
                        lookbackPeriod
                ))
                .withMessage(expectedMessage);
    }

    @DisplayName("조회 기간은 반감기보다 짧을 수 없다")
    @MethodSource("shortLookbackPeriods")
    @ParameterizedTest
    void rejectsLookbackPeriodShorterThanHalfLife(
            Duration halfLife,
            Duration lookbackPeriod
    ) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new FoodSearchScoringProperties(
                        new BigDecimal("4.0"),
                        new BigDecimal("3.0"),
                        new BigDecimal("2.0"),
                        new BigDecimal("1.0"),
                        halfLife,
                        lookbackPeriod
                ))
                .withMessage("검색 점수 조회 기간은 반감기보다 짧을 수 없습니다.");
    }

    private static Stream<Arguments> invalidBaseScores() {
        return Stream.of(
                Arguments.of(null, score(3), score(2), score(1),
                        "음식명 직접 검색 기본 점수: 값은 0보다 커야 합니다."),
                Arguments.of(score(4), BigDecimal.ZERO, score(2), score(1),
                        "요리 유형 기본 점수: 값은 0보다 커야 합니다."),
                Arguments.of(score(4), score(3), score(-1), score(1),
                        "카테고리 기본 점수: 값은 0보다 커야 합니다."),
                Arguments.of(score(4), score(3), score(2), BigDecimal.ZERO,
                        "태그 기본 점수: 값은 0보다 커야 합니다.")
        );
    }

    private static Stream<Arguments> invalidDurations() {
        return Stream.of(
                Arguments.of(null, Duration.ofDays(90),
                        "검색 점수 반감기: 기간은 0보다 길어야 합니다."),
                Arguments.of(Duration.ZERO, Duration.ofDays(90),
                        "검색 점수 반감기: 기간은 0보다 길어야 합니다."),
                Arguments.of(Duration.ofDays(-1), Duration.ofDays(90),
                        "검색 점수 반감기: 기간은 0보다 길어야 합니다."),
                Arguments.of(Duration.ofDays(30), null,
                        "검색 점수 조회 기간: 기간은 0보다 길어야 합니다."),
                Arguments.of(Duration.ofDays(30), Duration.ZERO,
                        "검색 점수 조회 기간: 기간은 0보다 길어야 합니다."),
                Arguments.of(Duration.ofDays(30), Duration.ofDays(-1),
                        "검색 점수 조회 기간: 기간은 0보다 길어야 합니다.")
        );
    }

    private static Stream<Arguments> shortLookbackPeriods() {
        return Stream.of(
                Arguments.of(Duration.ofDays(30), Duration.ofDays(29)),
                Arguments.of(Duration.ofDays(1), Duration.ofHours(23))
        );
    }

    private static BigDecimal score(int value) {
        return BigDecimal.valueOf(value);
    }
}
