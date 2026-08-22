package com.recommendfood.backend.food.internal.records;

import java.util.List;

public record FoodResponse(
        long id,
        String name,
        String cuisineType,
        String category,
        String shortDescription,
        String description,
        String imageUrl,
        List<String> tags,
        List<MukbangVideoResponse> videos,
        AiRecipeResponse aiRecipe
) {
}
