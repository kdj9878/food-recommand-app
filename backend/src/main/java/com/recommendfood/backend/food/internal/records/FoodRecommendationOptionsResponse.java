package com.recommendfood.backend.food.internal.records;

import java.util.List;

public record FoodRecommendationOptionsResponse(
        List<FoodOptionResponse> countries,
        List<FoodOptionResponse> categories
) {
}
