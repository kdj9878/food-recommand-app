package com.recommendfood.backend.food.internal.application;

import org.springframework.stereotype.Component;

import com.recommendfood.backend.food.internal.records.FoodRecommendationResponse;
import com.recommendfood.backend.food.internal.records.FoodRecommendationSummary;

@Component
public class FoodRecommendationResponseMapper {

    public FoodRecommendationResponse toResponse(FoodRecommendationSummary food) {
        return new FoodRecommendationResponse(
                String.valueOf(food.id()),
                food.cuisineType(),
                food.category(),
                food.name(),
                food.shortDescription(),
                food.imageUrl()
        );
    }
}
