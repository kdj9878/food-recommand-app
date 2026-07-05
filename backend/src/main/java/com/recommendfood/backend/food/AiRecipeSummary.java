package com.recommendfood.backend.food;

import java.util.List;

public record AiRecipeSummary(
        String summary,
        String serving,
        int cookingTimeMinutes,
        String difficulty,
        String sourceType,
        List<AiRecipeIngredientSummary> ingredients,
        List<String> steps
) {
}
