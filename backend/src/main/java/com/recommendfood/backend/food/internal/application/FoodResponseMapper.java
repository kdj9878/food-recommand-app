package com.recommendfood.backend.food.internal.application;

import org.springframework.stereotype.Component;

import com.recommendfood.backend.common.FoodImageUrlResolver;

import com.recommendfood.backend.food.FoodSummary;
import com.recommendfood.backend.food.AiRecipeIngredientSummary;
import com.recommendfood.backend.food.AiRecipeSummary;
import com.recommendfood.backend.food.MukbangVideoSummary;
import com.recommendfood.backend.food.internal.records.AiRecipeIngredientResponse;
import com.recommendfood.backend.food.internal.records.AiRecipeResponse;
import com.recommendfood.backend.food.internal.records.FoodResponse;
import com.recommendfood.backend.food.internal.records.MukbangVideoResponse;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class FoodResponseMapper {

    private final FoodImageUrlResolver imageUrlResolver;

    /**
     * 주어진 FoodSummary 객체를 FoodResponse 객체로 변환한다.
     *
     * @param food 변환할 FoodSummary 객체.
     *             이 객체는 음식 ID, 이름, 요리 유형, 카테고리, 짧은 설명, 상세 설명,
     *             이미지 URL, 태그 리스트, 먹방 비디오 리스트, AI 레시피 정보를 포함한다.
     * @return 변환된 FoodResponse 객체.
     *         음식 ID, 이름, 요리 유형, 카테고리, 짧은 설명, 상세 설명, 이미지 URL,
     *         태그 리스트, 먹방 비디오 응답 리스트, AI 레시피 응답 정보가 포함되며,
     *         상대 이미지 경로는 설정된 이미지 origin 기준 절대 URL로 변환한다.
     */
    public FoodResponse toResponse(FoodSummary food) {
        return new FoodResponse(
                food.id(),
                food.name(),
                food.cuisineType(),
                food.category(),
                food.shortDescription(),
                food.description(),
                imageUrlResolver.resolve(food.imageUrl()),
                food.tags(),
                food.videos().stream()
                        .map(this::toResponse)
                        .toList(),
                toResponse(food.aiRecipe())
        );
    }

    /**
     * 주어진 AiRecipeSummary 객체를 AiRecipeResponse 객체로 변환한다.
     *
     * @param recipe 변환할 AiRecipeSummary 객체.
     *               해당 객체는 요약, 제공 인원 수, 조리 시간(분), 난이도,
     *               출처 유형, 모델 이름, 재료 목록, 조리 단계를 포함한다.
     * @return 변환된 AiRecipeResponse 객체.
     *         요약, 제공 인원 수, 조리 시간(분), 난이도, 출처 유형, 모델 이름,
     *         재료 응답 객체 목록, 조리 단계를 포함하거나,
     *         입력으로 null이 전달된 경우 null을 반환한다.
     */
    public AiRecipeResponse toResponse(AiRecipeSummary recipe) {
        if (recipe == null) {
            return null;
        }
        return new AiRecipeResponse(
                recipe.summary(),
                recipe.serving(),
                recipe.cookingTimeMinutes(),
                recipe.difficulty(),
                recipe.sourceType(),
                recipe.ingredients().stream()
                        .map(this::toResponse)
                        .toList(),
                recipe.steps()
        );
    }

    /**
     * 주어진 AiRecipeIngredientSummary 객체를 AiRecipeIngredientResponse 객체로 변환한다.
     *
     * @param ingredient 변환할 AiRecipeIngredientSummary 객체.
     *                   해당 객체의 이름과 수량 정보를 포함한다.
     * @return 변환된 AiRecipeIngredientResponse 객체.
     *         이름과 수량 정보가 포함된다.
     */
    public AiRecipeIngredientResponse toResponse(AiRecipeIngredientSummary ingredient) {
        return new AiRecipeIngredientResponse(
                ingredient.name(),
                ingredient.amount()
        );
    }

    /**
     * 주어진 MukbangVideoSummary 객체를 MukbangVideoResponse 객체로 변환한다.
     *
     * @param video 변환할 MukbangVideoSummary 객체.
     *              해당 객체는 비디오 제목, 제작자, 업로드 경과 시간,
     *              좋아요 수, 조회 수, 썸네일 URL, 비디오 URL 정보를 포함한다.
     * @return 변환된 MukbangVideoResponse 객체.
     *         비디오 제목, 제작자, 업로드 경과 시간, 좋아요 수,
     *         조회 수, 썸네일 URL, 비디오 URL 정보를 포함한다.
     */
    public MukbangVideoResponse toResponse(MukbangVideoSummary video) {
        return new MukbangVideoResponse(
                video.title(),
                video.creator(),
                video.uploadedAgo(),
                video.likes(),
                video.views(),
                video.thumbnailUrl(),
                video.videoUrl()
        );
    }
}
