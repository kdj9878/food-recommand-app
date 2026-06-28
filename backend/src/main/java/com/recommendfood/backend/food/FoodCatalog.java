package com.recommendfood.backend.food;

import java.util.List;

public interface FoodCatalog {

    List<FoodRecommendationSummary> getRecommendedFoods(int limit);

    List<FoodSummary> findFoodsByIds(List<Long> ids);
}
