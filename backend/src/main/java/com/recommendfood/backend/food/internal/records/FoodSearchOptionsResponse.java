package com.recommendfood.backend.food.internal.records;

import java.util.List;

public record FoodSearchOptionsResponse(
        List<FoodOptionResponse> cuisineTypes,
        List<FoodOptionResponse> categories,
        List<FoodTagOptionResponse> tags
) {
}
