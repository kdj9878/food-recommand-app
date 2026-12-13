package com.recommendfood.common.localization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import com.recommendfood.common.domain.Food;
import com.recommendfood.common.domain.FoodAiRecipe;
import com.recommendfood.common.domain.FoodAiRecipeIngredient;

class RecipeSourceFingerprintTest {
    private FoodAiRecipe recipe(String summary, String serving, int time, String difficulty, String source, String name, String amount, String step) {
        var food = Food.create("밥", "rice", "KR", "RICE", "요약", "설명", List.of("RICE"));
        return FoodAiRecipe.create(food, summary, serving, time, difficulty, source,
                List.of(FoodAiRecipeIngredient.create(name, amount)), List.of(step));
    }

    @Test
    void matchesCrossLanguageUtf8LengthPrefixGoldenVectorAndIgnoresEntityIdentity() {
        var first = recipe("요약", "2인분", 10, "EASY", "CODEX_JSON", "밥", "1공기", "섞기");
        var other = recipe("요약", "2인분", 10, "EASY", "CODEX_JSON", "밥", "1공기", "섞기");
        assertThat(RecipeSourceFingerprint.of(first)).isEqualTo("f87808f9eb22560d4342ace3724d6b1bb70484bcb790a5ae393d4777609e6534");
        assertThat(RecipeSourceFingerprint.of(first)).isEqualTo(RecipeSourceFingerprint.of(other));
        assertThatThrownBy(() -> RecipeSourceFingerprint.of(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void everySharedCookingFieldInvalidatesTheReviewedRecipe() {
        String original = RecipeSourceFingerprint.of(recipe("요약", "2인분", 10, "EASY", "CODEX_JSON", "밥", "1공기", "섞기"));
        for (var changed : List.of(
                recipe("새 요약", "2인분", 10, "EASY", "CODEX_JSON", "밥", "1공기", "섞기"),
                recipe("요약", "3인분", 10, "EASY", "CODEX_JSON", "밥", "1공기", "섞기"),
                recipe("요약", "2인분", 11, "EASY", "CODEX_JSON", "밥", "1공기", "섞기"),
                recipe("요약", "2인분", 10, "HARD", "CODEX_JSON", "밥", "1공기", "섞기"),
                recipe("요약", "2인분", 10, "EASY", "OTHER", "밥", "1공기", "섞기"),
                recipe("요약", "2인분", 10, "EASY", "CODEX_JSON", "쌀", "1공기", "섞기"),
                recipe("요약", "2인분", 10, "EASY", "CODEX_JSON", "밥", "2공기", "섞기"),
                recipe("요약", "2인분", 10, "EASY", "CODEX_JSON", "밥", "1공기", "데우기"))) {
            assertThat(RecipeSourceFingerprint.of(changed)).isNotEqualTo(original);
        }
    }
}
