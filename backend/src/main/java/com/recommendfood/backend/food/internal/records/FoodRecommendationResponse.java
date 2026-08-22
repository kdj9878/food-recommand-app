package com.recommendfood.backend.food.internal.records;

/**
 * 음식 추천 응답 데이터를 나타내는 레코드 클래스.
 *
 * <p>
 * 이 클래스는 클라이언트에 제공되는 추천 음식 데이터를 표현하며,
 * 다음과 같은 정보를 포함한다:
 * </p>
 *
 * <ul>
 *   <li>id: 추천 음식의 고유 식별자</li>
 *   <li>cuisineType: 음식의 요리 유형 코드</li>
 *   <li>category: 음식의 카테고리 코드</li>
 *   <li>name: 추천 음식의 이름</li>
 *   <li>shortDescription: 음식에 대한 간단한 설명</li>
 *   <li>imageUrl: 추천 음식 이미지를 나타내는 URL</li>
 * </ul>
 */
public record FoodRecommendationResponse(
        String id,
        String cuisineType,
        String category,
        String name,
        String shortDescription,
        String imageUrl
) {
}
