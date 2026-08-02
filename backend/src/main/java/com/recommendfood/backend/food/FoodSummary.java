package com.recommendfood.backend.food;

import java.util.List;

/**
 * 음식 모듈이 다른 모듈에 제공하는 음식 상세 조회 결과입니다.
 *
 * <p>좋아요 모듈 등 음식 엔티티에 직접 의존하지 않아야 하는 소비자가
 * {@link FoodCatalog}을 통해 음식 표시 정보와 연관 콘텐츠를 조회할 때 사용합니다.</p>
 *
 * @param id 음식 식별자
 * @param name 화면에 표시할 음식 이름
 * @param cuisineType 음식의 요리 유형 코드
 * @param category 음식 카테고리 코드
 * @param shortDescription 목록이나 추천 카드에 표시할 짧은 설명
 * @param description 음식 상세 설명
 * @param imageUrl 음식 이미지 URL
 * @param tags 음식의 특징을 나타내는 태그 목록
 * @param videos 음식에 연결된 먹방 영상 요약 목록
 * @param aiRecipe 음식에 연결된 AI 레시피 요약, 레시피가 없으면 {@code null}
 */
public record FoodSummary(
        long id,
        String name,
        String cuisineType,
        String category,
        String shortDescription,
        String description,
        String imageUrl,
        List<String> tags,
        List<MukbangVideoSummary> videos,
        AiRecipeSummary aiRecipe
) {
}
