package com.recommendfood.common.domain;

import static com.recommendfood.common.utils.TextUtils.requireText;
import static com.recommendfood.common.utils.ValidationUtils.requireNotEmpty;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 음식 상세 페이지의 AI 레시피 데이터
 */
@Entity
@Table(name = "food_ai_recipes")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FoodAiRecipe {

    /**
     * AI 레시피 ID
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * 음식 ID
     */
    @OneToOne
    @JoinColumn(name = "food_id", nullable = false, unique = true)
    private Food food;

    /**
     * 레시피 요약
     */
    @Column(nullable = false, length = 500)
    private String summary;

    /**
     * 제공 인원 수
     */
    @Column(nullable = false, length = 30)
    private String serving;

    /**
     * 조리 시간 (분)
     */
    @Column(name = "cooking_time_minutes", nullable = false)
    private int cookingTimeMinutes;

    /**
     * 난이도
     */
    @Column(nullable = false, length = 30)
    private String difficulty;

    /**
     * 출처 유형
     */
    @Column(name = "source_type", nullable = false, length = 30)
    private String sourceType;

    /**
     * 재료 목록
     */
    @ElementCollection
    @CollectionTable(name = "food_ai_recipe_ingredients", joinColumns = @JoinColumn(name = "recipe_id"))
    @OrderColumn(name = "ingredient_order")
    private List<FoodAiRecipeIngredient> ingredients = new ArrayList<>();

    /**
     * 조리 단계 목록
     */
    @ElementCollection
    @CollectionTable(name = "food_ai_recipe_steps", joinColumns = @JoinColumn(name = "recipe_id"))
    @OrderColumn(name = "step_order")
    @Column(name = "step", nullable = false, columnDefinition = "TEXT")
    private List<String> steps = new ArrayList<>();

    private FoodAiRecipe(
            Food food,
            String summary,
            String serving,
            int cookingTimeMinutes,
            String difficulty,
            String sourceType,
            List<FoodAiRecipeIngredient> ingredients,
            List<String> steps
    ) {
        this.food = food;
        update(summary, serving, cookingTimeMinutes, difficulty, sourceType, ingredients, steps);
    }

    /**
     * 음식에 연결할 AI 레시피를 생성한다.
     *
     * @param food 식재료 정보를 포함한 Food 객체. null이 아니어야 함.
     * @param summary 레시피 요약 문자열. null이 아니어야 하며 비어 있지 않아야 함.
     * @param serving 제공 인원 수 또는 분량을 나타내는 문자열. null이 아니어야 함.
     * @param cookingTimeMinutes 0보다 큰 분 단위 조리 시간
     * @param difficulty 난이도 정보를 나타내는 문자열. null이 아니어야 하며 비어 있지 않아야 함.
     * @param sourceType 레시피 출처 유형을 나타내는 문자열. null이 아니어야 함.
     * @param ingredients 사용되는 재료 목록. null이 아니어야 하며 비어 있지 않아야 함.
     * @param steps 조리 단계를 나타내는 문자열 목록. null이 아니어야 하며 하나 이상의 단계가 포함되어야 함.
     * @return 생성된 AI 레시피
     * @throws IllegalArgumentException 조리 시간이 0 이하이거나 필수 문자열 또는 목록이
     *                                  {@code null} 또는 비어 있는 경우
     */
    public static FoodAiRecipe create(
            Food food,
            String summary,
            String serving,
            int cookingTimeMinutes,
            String difficulty,
            String sourceType,
            List<FoodAiRecipeIngredient> ingredients,
            List<String> steps
    ) {
        return new FoodAiRecipe(food, summary, serving, cookingTimeMinutes, difficulty, sourceType, ingredients, steps);
    }

    /**
     * 레시피 정보를 변경한다.
     *
     * @param summary 레시피 요약. null이 아니어야 하며 비어 있지 않아야 함.
     * @param serving 제공 인원 수 또는 분량을 나타내는 문자열. null이 아니어야 함.
     * @param cookingTimeMinutes 조리 시간(분 단위). 0보다 커야 함.
     * @param difficulty 레시피 난이도를 나타내는 문자열. null이 아니어야 하며 비어 있지 않아야 함.
     * @param sourceType 레시피 출처 유형을 나타내는 문자열. null이 아니어야 함.
     * @param ingredients 사용되는 재료 목록. null이 아니어야 하며 비어 있지 않아야 함.
     * @param steps 조리 단계를 나타내는 문자열 목록. null이 아니어야 하며 하나 이상의 단계가 포함되어야 함.
     * @throws IllegalArgumentException 조리 시간이 0 이하이거나 필수 문자열 또는 목록이
     *                                  {@code null} 또는 비어 있는 경우
     */
    public void update(
            String summary,
            String serving,
            int cookingTimeMinutes,
            String difficulty,
            String sourceType,
            List<FoodAiRecipeIngredient> ingredients,
            List<String> steps
    ) {
        if (cookingTimeMinutes <= 0) {
            throw new IllegalArgumentException("cookingTimeMinutes must be positive");
        }
        this.summary = requireText(summary, "recipeSummary");
        this.serving = requireText(serving, "recipeServing");
        this.cookingTimeMinutes = cookingTimeMinutes;
        this.difficulty = requireText(difficulty, "recipeDifficulty");
        this.sourceType = requireText(sourceType, "recipeSourceType");
        this.ingredients.clear();
        this.ingredients.addAll(requireIngredients(ingredients));
        this.steps.clear();
        this.steps.addAll(requireSteps(steps));
    }

    /**
     * 재료 목록이 비어 있지 않은지 검증하고 복사본을 반환한다.
     *
     * @param ingredients 유효성을 검증할 재료 목록. null이 아니며 비어 있지 않아야 함.
     * @return 입력받은 재료 목록의 복사본을 반환.
     * @throws IllegalArgumentException 입력받은 재료 목록이 null이거나 비어 있는 경우 발생.
     */
    private static List<FoodAiRecipeIngredient> requireIngredients(List<FoodAiRecipeIngredient> ingredients) {
        return new ArrayList<>(requireNotEmpty(ingredients, "recipeIngredients"));
    }

    /**
     * 조리 단계 목록과 각 단계의 텍스트를 검증하고 정규화된 복사본을 반환한다.
     *
     * @param steps 유효성을 검증할 조리 단계 목록. null이 아니어야 하며 비어 있지 않아야 함.
     * @return 입력받은 조리 단계 목록의 복사본을 반환.
     * @throws IllegalArgumentException 목록이 {@code null} 또는 비어 있거나 단계가 공백 문자열인 경우
     */
    private static List<String> requireSteps(List<String> steps) {
        List<String> normalizedSteps = requireNotEmpty(steps, "aiRecipeSteps").stream()
                .map(step -> requireText(step, "recipeStep"))
                .toList();
        if (normalizedSteps.isEmpty()) {
            throw new IllegalArgumentException("aiRecipeSteps must not be empty");
        }
        return new ArrayList<>(normalizedSteps);
    }

}
