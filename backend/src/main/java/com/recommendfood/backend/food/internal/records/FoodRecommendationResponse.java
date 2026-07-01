package com.recommendfood.backend.food.internal.records;

/**
 * 음식 추천 응답 데이터를 표현하는 레코드 클래스.
 * <p>
 * 이 클래스는 특정 음식 추천 항목의 간략한 정보를 포함한다.
 * 음식 추천 API의 응답 데이터로 사용된다.
 * </p>
 *
 * <ul>
 *   <li>id: 추천된 음식의 고유 식별자</li>
 *   <li>category: 추천된 음식의 카테고리</li>
 *   <li>name: 추천된 음식의 이름</li>
 *   <li>shortDescription: 추천된 음식에 대한 간단한 설명</li>
 * </ul>
 */
public record FoodRecommendationResponse(
        String id,
        String category,
        String name,
        String shortDescription,
        String imageUrl
) {
}
