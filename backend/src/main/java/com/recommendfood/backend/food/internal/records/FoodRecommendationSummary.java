package com.recommendfood.backend.food.internal.records;

public record FoodRecommendationSummary(
        Long id,
        String cuisineType,
        String category,
        String name,
        String shortDescription,
        String imageUrl
) {
}
