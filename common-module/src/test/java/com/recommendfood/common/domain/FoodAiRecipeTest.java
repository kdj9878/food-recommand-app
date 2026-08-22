package com.recommendfood.common.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FoodAiRecipeTest {

    @DisplayName("음식에 레시피가 없으면 생성하고 다시 갱신하면 기존 레시피를 변경한다")
    @Test
    void createsAndUpdatesRecipeThroughFood() {
        Food food = food();
        FoodAiRecipeIngredient tofu = FoodAiRecipeIngredient.create(" 순두부 ", " 1봉 ");

        food.updateAiRecipe(
                " 간단한 조리법 ",
                " 2인분 ",
                20,
                " 쉬움 ",
                " AI ",
                List.of(tofu),
                List.of(" 재료를 준비한다 ", " 끓인다 ")
        );

        FoodAiRecipe recipe = food.getAiRecipe();
        assertThat(recipe.getFood()).isSameAs(food);
        assertThat(recipe.getSummary()).isEqualTo("간단한 조리법");
        assertThat(recipe.getServing()).isEqualTo("2인분");
        assertThat(recipe.getCookingTimeMinutes()).isEqualTo(20);
        assertThat(recipe.getDifficulty()).isEqualTo("쉬움");
        assertThat(recipe.getSourceType()).isEqualTo("AI");
        assertThat(recipe.getIngredients()).containsExactly(tofu);
        assertThat(recipe.getSteps()).containsExactly("재료를 준비한다", "끓인다");
        assertThat(tofu.getName()).isEqualTo("순두부");
        assertThat(tofu.getAmount()).isEqualTo("1봉");

        FoodAiRecipeIngredient kimchi = FoodAiRecipeIngredient.create("김치", "100g");
        food.updateAiRecipe(
                "갱신된 조리법",
                "1인분",
                10,
                "보통",
                "EDITOR",
                List.of(kimchi),
                List.of("완성한다")
        );

        assertThat(food.getAiRecipe()).isSameAs(recipe);
        assertThat(recipe.getSummary()).isEqualTo("갱신된 조리법");
        assertThat(recipe.getIngredients()).containsExactly(kimchi);
        assertThat(recipe.getSteps()).containsExactly("완성한다");
    }

    @DisplayName("레시피는 입력 컬렉션을 복사해 보관한다")
    @Test
    void copiesRecipeCollections() {
        List<FoodAiRecipeIngredient> ingredients = new ArrayList<>(
                List.of(FoodAiRecipeIngredient.create("두부", "1모"))
        );
        List<String> steps = new ArrayList<>(List.of("두부를 넣는다"));

        FoodAiRecipe recipe = FoodAiRecipe.create(
                food(), "요약", "1인분", 10, "쉬움", "AI", ingredients, steps
        );
        ingredients.add(FoodAiRecipeIngredient.create("소금", "약간"));
        steps.add("간을 맞춘다");

        assertThat(recipe.getIngredients()).hasSize(1);
        assertThat(recipe.getSteps()).containsExactly("두부를 넣는다");
    }

    @DisplayName("조리 시간과 레시피 목록을 검증한다")
    @Test
    void validatesRecipeValues() {
        Food food = food();
        List<FoodAiRecipeIngredient> ingredients =
                List.of(FoodAiRecipeIngredient.create("두부", "1모"));

        assertThatThrownBy(() -> FoodAiRecipe.create(
                food, "요약", "1인분", 0, "쉬움", "AI", ingredients, List.of("조리한다")
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("cookingTimeMinutes must be positive");
        assertThatThrownBy(() -> FoodAiRecipe.create(
                food, "요약", "1인분", 10, "쉬움", "AI", List.of(), List.of("조리한다")
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("recipeIngredients: 하나 이상의 항목이 필요합니다.");
        assertThatThrownBy(() -> FoodAiRecipe.create(
                food, "요약", "1인분", 10, "쉬움", "AI", ingredients, List.of(" ")
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("recipeStep: 값은 비어 있을 수 없습니다.");
        assertThatThrownBy(() -> FoodAiRecipeIngredient.create(" ", "1모"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("ingredientName: 값은 비어 있을 수 없습니다.");
        assertThatThrownBy(() -> FoodAiRecipeIngredient.create("두부", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("ingredientAmount: 값은 비어 있을 수 없습니다.");
    }

    private Food food() {
        return Food.create(
                "순두부찌개", "Sundubu Jjigae", "한식", "찌개",
                "부드럽고 얼큰한 찌개", "순두부로 끓인 찌개", List.of("한식")
        );
    }
}
