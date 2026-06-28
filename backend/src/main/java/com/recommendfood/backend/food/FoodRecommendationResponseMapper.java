package com.recommendfood.backend.food;

import org.springframework.stereotype.Component;

@Component
public class FoodRecommendationResponseMapper {

    public FoodRecommendationResponse toResponse(FoodRecommendationSummary food) {
        return new FoodRecommendationResponse(
                String.valueOf(food.id()),
                food.category(),
                food.name(),
                food.shortDescription(),
                food.imageUrl()
        );
    }
}
