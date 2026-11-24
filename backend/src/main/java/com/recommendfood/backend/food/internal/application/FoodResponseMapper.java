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
     * 음식 상세 요약을 HTTP 응답으로 변환한다.
     *
     * @param food 표시 이름으로 변환된 음식 요약
     * @return 상대 이미지 경로에 환경별 이미지 origin을 적용한 응답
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
     * AI 레시피 요약을 HTTP 응답으로 변환한다.
     *
     * @param recipe 레시피 요약 또는 {@code null}
     * @return 레시피 응답, 입력이 {@code null}이면 {@code null}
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
     * AI 레시피 재료를 HTTP 응답으로 변환한다.
     *
     * @param ingredient 재료 요약
     * @return 이름과 분량을 담은 응답
     */
    public AiRecipeIngredientResponse toResponse(AiRecipeIngredientSummary ingredient) {
        return new AiRecipeIngredientResponse(
                ingredient.name(),
                ingredient.amount()
        );
    }

    /**
     * 먹방 영상 요약을 HTTP 응답으로 변환한다.
     *
     * @param video 경과 시간과 횟수 표시가 적용된 영상 요약
     * @return 표시값을 유지한 영상 응답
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
