package com.recommendfood.backend.likes.internal.application;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.backend.food.FoodCatalog;
import com.recommendfood.backend.food.FoodSummary;
import com.recommendfood.backend.likes.internal.repository.LikedFoodRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class LikedFoodsService {

    private static final long DEFAULT_MEMBER_ID = 1L;

    private final FoodCatalog foodCatalog;
    private final LikedFoodRepository likedFoodRepository;

    @Transactional(readOnly = true)
    public List<FoodSummary> getLikedFoods() {
        List<Long> likedFoodIds = likedFoodRepository.findByMemberIdOrderByCreatedAtDesc(DEFAULT_MEMBER_ID).stream()
                .map(likedFood -> likedFood.getFoodId())
                .toList();
        Map<Long, FoodSummary> foodsById = foodCatalog.findFoodsByIds(likedFoodIds).stream()
                .collect(Collectors.toMap(FoodSummary::id, Function.identity()));
        return likedFoodIds.stream()
                .map(foodsById::get)
                .filter(food -> food != null)
                .toList();
    }

    @Transactional
    public void removeLikedFood(long foodId) {
        likedFoodRepository.deleteByMemberIdAndFoodId(DEFAULT_MEMBER_ID, foodId);
    }

    @Transactional
    public void clearLikedFoods() {
        likedFoodRepository.deleteByMemberId(DEFAULT_MEMBER_ID);
    }
}
