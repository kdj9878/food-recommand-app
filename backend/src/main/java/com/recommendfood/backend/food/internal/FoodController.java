package com.recommendfood.backend.food.internal;

import com.recommendfood.backend.food.FoodSummary;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

@Validated
@RestController
@RequestMapping("/api/foods")
@RequiredArgsConstructor
class FoodController {

    private final FoodService foodService;

    @GetMapping("/recommendations")
    List<FoodSummary> recommendations(
            @RequestParam(defaultValue = "10") @Min(1) @Max(10) int limit
    ) {
        return foodService.getRecommendedFoods(limit);
    }
}
