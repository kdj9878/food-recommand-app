package com.recommendfood.backend.searchhistory.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.LongStream;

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

        BigDecimal score = calculator.calculateScores(List.of(candidate), preferences).get(7L);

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

        assertThat(calculator.calculateScores(List.of(candidate(Set.of("SPICY"))), preferences).get(7L))
                .isEqualByComparingTo(BigDecimal.ZERO);
    }

    @DisplayName("같은 조건의 선호도가 여러 개면 점수를 합산한다")
    @Test
    void combinesDuplicatePreferenceScores() {
        List<FoodSearchPreference> preferences = List.of(
                preference(FoodSearchPreferenceType.CUISINE_TYPE, "JP", "2.0"),
                preference(FoodSearchPreferenceType.CUISINE_TYPE, "JP", "3.0")
        );

        assertThat(calculator.calculateScores(List.of(candidate(Set.of())), preferences).get(7L))
                .isEqualByComparingTo("2.0");
    }

    @DisplayName("선호도 목록이 비어 있으면 0점을 반환한다")
    @Test
    void returnsZeroForEmptyPreferences() {
        assertThat(calculator.calculateScores(List.of(candidate(Set.of())), List.of()).get(7L))
                .isEqualByComparingTo(BigDecimal.ZERO);
    }

    @DisplayName("천 개 후보가 같은 선호도 인덱스를 공유하고 다음 요청의 점수와 분리된다")
    @Test
    void indexesPreferencesOnceForAllCandidatesWithoutRetainingRequestState() {
        List<FoodSearchPreference> preferences = spy(new ArrayList<>(List.of(
                preference(FoodSearchPreferenceType.CUISINE_TYPE, "JP", "2.0"),
                preference(FoodSearchPreferenceType.CUISINE_TYPE, "JP", "3.0"),
                preference(FoodSearchPreferenceType.FOOD, "7", "4.0")
        )));
        var candidates = LongStream.rangeClosed(1, 1_000)
                .mapToObj(id -> new FoodSearchPreferenceCandidate(id, "JP", "NOODLE", Set.of()))
                .toList();

        var scores = calculator.calculateScores(candidates, preferences);

        assertThat(scores).hasSize(1_000);
        assertThat(scores.get(7L)).isEqualByComparingTo("2.4");
        assertThat(scores.get(1L)).isEqualByComparingTo("2.0");
        verify(preferences).iterator();
        assertThat(calculator.calculateScores(candidates, List.of()).values())
                .allSatisfy(score -> assertThat(score).isEqualByComparingTo(BigDecimal.ZERO));
    }

    @DisplayName("후보가 없으면 선호도 인덱스를 구성하지 않는다")
    @Test
    void skipsPreferencesForEmptyCandidates() {
        List<FoodSearchPreference> preferences = spy(new ArrayList<>());

        assertThat(calculator.calculateScores(List.of(), preferences)).isEmpty();
        verifyNoInteractions(preferences);
    }

    @DisplayName("중복 음식 ID는 기존 반복 계산처럼 마지막 후보의 점수를 유지한다")
    @Test
    void keepsLastCandidateScoreForDuplicateFoodIds() {
        var last = new FoodSearchPreferenceCandidate(7L, "KR", "RICE", Set.of("SPICY"));
        var preferences = List.of(
                preference(FoodSearchPreferenceType.CUISINE_TYPE, "JP", "5.0"),
                preference(FoodSearchPreferenceType.TAG, "SPICY", "3.0")
        );

        var scores = calculator.calculateScores(List.of(candidate(Set.of()), last), preferences);

        assertThat(scores).hasSize(1);
        assertThat(scores.get(7L)).isEqualByComparingTo("0.6");
    }

    private FoodSearchPreferenceCandidate candidate(Set<String> tags) {
        return new FoodSearchPreferenceCandidate(7L, "JP", "NOODLE", tags);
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
