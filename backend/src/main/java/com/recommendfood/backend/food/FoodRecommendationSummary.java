package com.recommendfood.backend.food;

public record FoodRecommendationSummary(
        Long id,
        String category,
        String name,
        String shortDescription,
        String imageUrl
) {
}
