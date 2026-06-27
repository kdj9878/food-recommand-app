package com.recommendfood.backend.food;

import java.util.List;

public interface FoodCatalog {

    List<FoodSummary> getRecommendedFoods(int limit);

    List<FoodSummary> findFoodsByIds(List<Long> ids);
}
