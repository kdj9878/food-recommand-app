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
                new FoodSearchPreferenceCandidate(1L, "JP", "NOODLE", tags, null);

        tags.add("MILD");

        assertThat(candidate.tagCodes()).containsExactly("SPICY");
        assertThatThrownBy(() -> candidate.tagCodes().add("NEW"))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @DisplayName("후보의 음식 ID와 조건 코드를 검증한다")
    @Test
    void rejectsInvalidCandidateAttributes() {
        assertThatThrownBy(() ->
                new FoodSearchPreferenceCandidate(0L, "JP", "NOODLE", Set.of(), null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("음식 ID는 1 이상이어야 합니다.");
        assertThatThrownBy(() ->
                new FoodSearchPreferenceCandidate(1L, " ", "NOODLE", Set.of(), null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
                new FoodSearchPreferenceCandidate(1L, "JP", " ", Set.of(), null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
                new FoodSearchPreferenceCandidate(
                        1L,
                        "JP",
                        "NOODLE",
                        Set.of(" "),
                        null
                ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("태그 코드는 공백일 수 없습니다.");
    }
}
