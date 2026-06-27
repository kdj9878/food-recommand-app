package com.recommendfood.backend.food.internal;

import com.recommendfood.backend.food.FoodCatalog;
import com.recommendfood.backend.food.FoodSummary;
import java.util.List;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
class FoodService implements FoodCatalog {

    private final MockFoodRepository foodRepository;

    @Override
    public List<FoodSummary> getRecommendedFoods(int limit) {
        return foodRepository.findAll().stream()
                .limit(limit)
                .toList();
    }

    @Override
    public List<FoodSummary> findFoodsByIds(List<Long> ids) {
        return foodRepository.findAll().stream()
                .filter(food -> ids.contains(food.id()))
                .toList();
    }
}
