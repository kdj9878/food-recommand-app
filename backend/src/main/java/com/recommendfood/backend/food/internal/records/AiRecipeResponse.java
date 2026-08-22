package com.recommendfood.backend.food.internal.records;

import java.util.List;

public record AiRecipeResponse(
        String summary,
        String serving,
        int cookingTimeMinutes,
        String difficulty,
        String sourceType,
        List<AiRecipeIngredientResponse> ingredients,
        List<String> steps
) {
}
