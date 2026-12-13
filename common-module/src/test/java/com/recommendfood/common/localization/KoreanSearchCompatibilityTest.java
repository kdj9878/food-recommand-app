package com.recommendfood.common.localization;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.recommendfood.common.domain.searchhistory.FoodSearchCondition;

class KoreanSearchCompatibilityTest {
    @Test
    void preservesExistingNormalizedConditionsAndFingerprint() {
        var condition = FoodSearchCondition.create("  라멘  ", List.of("KR", "JP", "KR"),
                List.of("NOODLE"), List.of("SPICY", "HOT"));
        assertThat(condition.query()).isEqualTo("라멘");
        assertThat(condition.normalizedQuery()).isEqualTo("라멘");
        assertThat(condition.cuisineTypeCodes()).isEqualTo("JP,KR");
        assertThat(condition.categoryCodes()).isEqualTo("NOODLE");
        assertThat(condition.tagCodes()).isEqualTo("HOT,SPICY");
        assertThat(condition.fingerprint())
                .isEqualTo("e8462a1144f5d40f684201186017b2d1bb33d4658b91b15991c0dc9ab25314fc");
    }

    @Test
    void doesNotApplyJapaneseKanaConversionToExistingKoreanConditions() {
        var condition = FoodSearchCondition.create("  ＲＡＭＥＮ　スシ  ", List.of(), List.of(), List.of());
        assertThat(condition.query()).isEqualTo("RAMEN スシ");
        assertThat(condition.normalizedQuery()).isEqualTo("ramen スシ");
        assertThat(condition.normalizedQuery()).isNotEqualTo(JapaneseSearchNormalizer.normalize(condition.query()));
    }
}
