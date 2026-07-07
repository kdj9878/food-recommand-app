package com.recommendfood.backend.food.internal.records;

import java.util.List;

public record FoodRecommendationOptionsResponse(
        List<FoodOptionResponse> cuisineTypes,
        List<FoodOptionResponse> categories
) {
}
