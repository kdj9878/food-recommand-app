package com.recommendfood.backend.food.internal.application;

import org.springframework.stereotype.Component;

import com.recommendfood.backend.common.FoodImageUrlResolver;

import com.recommendfood.backend.food.internal.records.FoodRecommendationResponse;
import com.recommendfood.backend.food.internal.records.FoodRecommendationSummary;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class FoodRecommendationResponseMapper {

    private final FoodImageUrlResolver imageUrlResolver;

    /**
     * 추천·검색 음식의 이미지 경로를 환경별 이미지 URL로 변환한다.
     *
     * @param food 조회된 음식 요약
     * @return 공통 이미지 URL 규칙이 적용된 음식 응답
     */
    public FoodRecommendationResponse toResponse(FoodRecommendationSummary food) {
        return new FoodRecommendationResponse(
                String.valueOf(food.id()),
                food.cuisineType(),
                food.category(),
                food.name(),
                food.shortDescription(),
                imageUrlResolver.resolve(food.imageUrl())
        );
    }
}
