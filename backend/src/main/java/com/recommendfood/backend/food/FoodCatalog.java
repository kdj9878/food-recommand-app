package com.recommendfood.backend.food;

import java.util.List;

public interface FoodCatalog {

    List<FoodSummary> findFoodsByIds(List<Long> ids);
}
