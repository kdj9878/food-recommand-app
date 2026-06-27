package com.recommendfood.backend.likes.internal;

import com.recommendfood.backend.food.FoodSummary;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/me/liked-foods")
@RequiredArgsConstructor
class LikedFoodsController {

    private final LikedFoodsService likedFoodsService;

    @GetMapping
    List<FoodSummary> likedFoods() {
        return likedFoodsService.getLikedFoods();
    }

    @DeleteMapping("/{foodId}")
    ResponseEntity<Void> removeLikedFood(@PathVariable long foodId) {
        likedFoodsService.removeLikedFood(foodId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping
    ResponseEntity<Void> clearLikedFoods() {
        likedFoodsService.clearLikedFoods();
        return ResponseEntity.noContent().build();
    }
}
