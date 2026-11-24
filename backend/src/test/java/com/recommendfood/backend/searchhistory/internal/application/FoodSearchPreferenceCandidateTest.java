package com.recommendfood.backend.searchhistory.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.LinkedHashSet;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.recommendfood.backend.searchhistory.FoodSearchPreferenceCandidate;

class FoodSearchPreferenceCandidateTest {

    @DisplayName("후보 태그를 중복 제거한 불변 집합으로 복사한다")
    @Test
    void copiesTagsAsImmutableSet() {
        Set<String> tags = new LinkedHashSet<>();
        tags.add("SPICY");
        var candidate =
                new FoodSearchPreferenceCandidate(1L, "JP", "NOODLE", tags);

        tags.add("MILD");

        assertThat(candidate.tagCodes()).containsExactly("SPICY");
        assertThatThrownBy(() -> candidate.tagCodes().add("NEW"))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @DisplayName("태그 없는 후보도 허용하고 빈 불변 집합을 유지한다")
    @Test
    void acceptsEmptyTags() {
        var candidate = new FoodSearchPreferenceCandidate(1L, "JP", "NOODLE", Set.of());

        assertThat(candidate.tagCodes()).isEmpty();
        assertThatThrownBy(() -> candidate.tagCodes().add("SPICY"))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @DisplayName("태그 집합이나 태그 원소가 null이면 기존처럼 거부한다")
    @Test
    void rejectsNullTagsAndElements() {
        assertThatThrownBy(() -> new FoodSearchPreferenceCandidate(1L, "JP", "NOODLE", null))
                .isInstanceOf(NullPointerException.class);

        Set<String> tags = new LinkedHashSet<>();
        tags.add(null);
        assertThatThrownBy(() -> new FoodSearchPreferenceCandidate(1L, "JP", "NOODLE", tags))
                .isInstanceOf(NullPointerException.class);
    }

    @DisplayName("후보의 음식 ID와 조건 코드를 검증한다")
    @Test
    void rejectsInvalidCandidateAttributes() {
        assertThatThrownBy(() ->
                new FoodSearchPreferenceCandidate(0L, "JP", "NOODLE", Set.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("음식 ID는 1 이상이어야 합니다.");
        assertThatThrownBy(() ->
                new FoodSearchPreferenceCandidate(1L, " ", "NOODLE", Set.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
                new FoodSearchPreferenceCandidate(1L, "JP", " ", Set.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
                new FoodSearchPreferenceCandidate(
                        1L,
                        "JP",
                        "NOODLE",
                        Set.of(" ")
                ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("태그 코드는 공백일 수 없습니다.");
    }
}
