package com.recommendfood.backend.food.internal.records;

import java.util.List;

/**
 * 추천 처리 유형과 음식 목록을 함께 전달하는 결과
 *
 * @param type 적용한 추천 유형
 * @param recommendations 반환할 음식 목록
 */
public record FoodRecommendationResult(
        FoodRecommendationType type,
        List<FoodRecommendationSummary> recommendations
) {
}
