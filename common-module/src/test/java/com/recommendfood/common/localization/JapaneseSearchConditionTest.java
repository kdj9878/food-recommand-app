package com.recommendfood.common.localization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.recommendfood.common.domain.searchhistory.FoodSearchCondition;
import com.recommendfood.common.domain.searchhistory.FoodSearchSession;

class JapaneseSearchConditionTest {
    @Test
    void sameJapaneseKanaHasOneFingerprintAndLocaleIsPreserved() {
        var first = condition(" ｽｼ ", ContentLanguage.JAPANESE);
        assertThat(first.normalizedQuery()).isEqualTo("すし");
        assertThat(first.query()).isEqualTo("スシ");
        assertThat(first.fingerprint()).isEqualTo(condition("すし", ContentLanguage.JAPANESE).fingerprint());
        var session = FoodSearchSession.create(UUID.randomUUID(), UUID.randomUUID(), "ｽｼ", List.of(), List.of(), List.of(),
                1, Instant.parse("2026-12-13T00:00:00Z"), ContentLanguage.JAPANESE);
        assertThat(session.getQueryLocale()).isEqualTo("ja");
        assertThat(session.getNormalizedQuery()).isEqualTo("すし");
    }

    @Test
    void languageSeparatesIdenticalLatinSearchesWithoutChangingKorean() {
        var ko = condition("RAMEN", ContentLanguage.KOREAN);
        var ja = condition("RAMEN", ContentLanguage.JAPANESE);
        assertThat(ko.normalizedQuery()).isEqualTo(ja.normalizedQuery());
        assertThat(ko.fingerprint()).isNotEqualTo(ja.fingerprint());
        assertThat(ko).isEqualTo(FoodSearchCondition.create("RAMEN", List.of(), List.of(), List.of()));
    }

    @Test
    void checksJapaneseStorageBoundsAndEmptyConditions() {
        assertThat(condition("あ".repeat(100), ContentLanguage.JAPANESE).normalizedQuery()).hasSize(100);
        assertThatThrownBy(() -> condition("あ".repeat(101), ContentLanguage.JAPANESE)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> condition("İ".repeat(60), ContentLanguage.JAPANESE)).isInstanceOf(IllegalArgumentException.class);
        assertThat(condition("İ".repeat(60), ContentLanguage.KOREAN).normalizedQuery()).hasSize(120);
        assertThatThrownBy(() -> condition("　", ContentLanguage.JAPANESE)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> condition("すし", null)).isInstanceOf(NullPointerException.class);
    }

    private FoodSearchCondition condition(String query, ContentLanguage language) {
        return FoodSearchCondition.create(query, List.of(), List.of(), List.of(), language);
    }
}
