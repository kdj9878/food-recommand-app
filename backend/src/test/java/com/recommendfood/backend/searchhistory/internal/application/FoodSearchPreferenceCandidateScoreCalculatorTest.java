package com.recommendfood.backend.searchhistory.internal.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.recommendfood.backend.searchhistory.FoodSearchPreferenceCandidate;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceType;

class FoodSearchPreferenceCandidateScoreCalculatorTest {

    private static final Instant CALCULATED_AT = Instant.parse("2026-07-25T12:00:00Z");

    FoodSearchPreferenceCandidateScoreCalculator calculator;

    @BeforeEach
    void setUp() {
        calculator = new FoodSearchPreferenceCandidateScoreCalculator(properties());
    }

    @DisplayName("음식, 요리 유형, 카테고리와 모든 일치 태그의 가중 점수를 합산한다")
    @Test
    void calculatesWeightedCandidateScore() {
        var candidate = candidate(Set.of("SPICY", "NOODLE"));
        List<FoodSearchPreference> preferences = List.of(
                preference(FoodSearchPreferenceType.FOOD, "7", "4.0"),
                preference(FoodSearchPreferenceType.CUISINE_TYPE, "JP", "4.5"),
                preference(FoodSearchPreferenceType.CATEGORY, "NOODLE", "6.0"),
                preference(FoodSearchPreferenceType.TAG, "SPICY", "3.0"),
                preference(FoodSearchPreferenceType.TAG, "NOODLE", "2.0"),
                preference(FoodSearchPreferenceType.TAG, "UNMATCHED", "100.0")
        );

        BigDecimal score = calculator.calculate(candidate, preferences);

        assertThat(score).isEqualByComparingTo("5.0");
    }

    @DisplayName("후보 속성과 일치하는 선호도가 없으면 0점을 반환한다")
    @Test
    void returnsZeroWhenNoPreferenceMatches() {
        List<FoodSearchPreference> preferences = List.of(
                preference(FoodSearchPreferenceType.FOOD, "8", "4.0"),
                preference(FoodSearchPreferenceType.CUISINE_TYPE, "KR", "3.0"),
                preference(FoodSearchPreferenceType.CATEGORY, "RICE", "2.0"),
                preference(FoodSearchPreferenceType.TAG, "MILD", "1.0")
        );

        assertThat(calculator.calculate(candidate(Set.of("SPICY")), preferences))
                .isEqualByComparingTo(BigDecimal.ZERO);
    }

    @DisplayName("같은 조건의 선호도가 여러 개면 점수를 합산한다")
    @Test
    void combinesDuplicatePreferenceScores() {
        List<FoodSearchPreference> preferences = List.of(
                preference(FoodSearchPreferenceType.CUISINE_TYPE, "JP", "2.0"),
                preference(FoodSearchPreferenceType.CUISINE_TYPE, "JP", "3.0")
        );

        assertThat(calculator.calculate(candidate(Set.of()), preferences))
                .isEqualByComparingTo("2.0");
    }

    @DisplayName("선호도 목록이 비어 있으면 0점을 반환한다")
    @Test
    void returnsZeroForEmptyPreferences() {
        assertThat(calculator.calculate(candidate(Set.of()), List.of()))
                .isEqualByComparingTo(BigDecimal.ZERO);
    }

    private FoodSearchPreferenceCandidate candidate(Set<String> tags) {
        return new FoodSearchPreferenceCandidate(7L, "JP", "NOODLE", tags, null);
    }

    private FoodSearchPreference preference(
            FoodSearchPreferenceType type,
            String key,
            String score
    ) {
        return new FoodSearchPreference(type, key, new BigDecimal(score), CALCULATED_AT);
    }

    private FoodSearchPreferenceCandidateScoringProperties properties() {
        return new FoodSearchPreferenceCandidateScoringProperties(
                new BigDecimal("0.1"),
                new BigDecimal("0.4"),
                new BigDecimal("0.3"),
                new BigDecimal("0.2")
        );
    }
}
