package com.recommendfood.backend.likes.internal;

import com.recommendfood.backend.food.FoodCatalog;
import com.recommendfood.backend.food.FoodSummary;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
class LikedFoodsService {

    private final FoodCatalog foodCatalog;
    private final List<Long> likedFoodIds = new ArrayList<>(List.of(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L, 10L));

    List<FoodSummary> getLikedFoods() {
        return foodCatalog.findFoodsByIds(likedFoodIds);
    }

    void removeLikedFood(long foodId) {
        likedFoodIds.remove(foodId);
    }

    void clearLikedFoods() {
        likedFoodIds.clear();
    }
}
