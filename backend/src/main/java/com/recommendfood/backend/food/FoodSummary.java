package com.recommendfood.backend.food;

import java.util.List;

public record FoodSummary(
        long id,
        String name,
        String cuisineType,
        String category,
        String shortDescription,
        String description,
        String imageUrl,
        List<String> tags,
        List<MukbangVideoSummary> videos,
        AiRecipeSummary aiRecipe
) {
}
