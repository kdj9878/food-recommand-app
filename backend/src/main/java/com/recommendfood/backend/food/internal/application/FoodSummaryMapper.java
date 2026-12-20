package com.recommendfood.backend.food.internal.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Component;

import com.recommendfood.backend.food.AiRecipeIngredientSummary;
import com.recommendfood.backend.food.AiRecipeSummary;
import com.recommendfood.backend.food.internal.records.FoodRecommendationSummary;
import com.recommendfood.backend.food.FoodSummary;
import com.recommendfood.backend.food.MukbangVideoSummary;
import com.recommendfood.common.domain.Food;
import com.recommendfood.common.domain.FoodAiRecipe;
import com.recommendfood.common.domain.FoodAiRecipeIngredient;
import com.recommendfood.common.domain.MukbangVideo;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
class FoodSummaryMapper {

    private final FoodOptionService foodOptionService;
    private final Clock clock;

    /** 사용자 확정 30일 유효기간의 공통 조회 경계. */
    Instant videoEvidenceCutoff() {
        return clock.instant().minus(Duration.ofDays(30));
    }

    /**
     * 요리 유형과 카테고리를 표시 이름으로 변환한 추천 요약.
     */
    FoodRecommendationSummary toRecommendationSummary(Food food) {
        return new FoodRecommendationSummary(
                food.getId(),
                displayCuisineType(food.getCuisineType()),
                displayCategory(food.getCategory()),
                food.getName(),
                food.getShortDescription(),
                food.getImageUrl()
        );
    }

    /**
     * 옵션 코드와 태그를 표시 이름으로 변환한 음식 상세 요약.
     */
    FoodSummary toSummary(Food food) {
        Instant cutoff = videoEvidenceCutoff();
        return new FoodSummary(
                food.getId(),
                food.getName(),
                displayCuisineType(food.getCuisineType()),
                displayCategory(food.getCategory()),
                food.getShortDescription(),
                food.getDescription(),
                food.getImageUrl(),
                food.getTags().stream()
                        .map(this::displayTag)
                        .toList(),
                food.getVideos().stream()
                        .filter(video -> video.isPublishable(cutoff))
                        .map(this::toMukbangVideoSummary)
                        .toList(),
                toAiRecipeSummary(food.getAiRecipe())
        );
    }

    /**
     * AI 레시피 요약. 레시피가 없으면 {@code null}.
     */
    AiRecipeSummary toAiRecipeSummary(FoodAiRecipe recipe) {
        if (recipe == null) {
            return null;
        }
        return new AiRecipeSummary(
                recipe.getSummary(),
                recipe.getServing(),
                recipe.getCookingTimeMinutes(),
                recipe.getDifficulty(),
                recipe.getSourceType(),
                recipe.getIngredients().stream()
                        .map(this::toAiRecipeIngredientSummary)
                        .toList(),
                List.copyOf(recipe.getSteps())
        );
    }

    /**
     * AI 레시피 재료의 이름과 분량 요약.
     */
    AiRecipeIngredientSummary toAiRecipeIngredientSummary(FoodAiRecipeIngredient ingredient) {
        return new AiRecipeIngredientSummary(
                ingredient.getName(),
                ingredient.getAmount()
        );
    }

    /**
     * 업로드 경과 문구와 축약한 좋아요·조회 수를 포함한 영상 요약.
     */
    MukbangVideoSummary toMukbangVideoSummary(MukbangVideo video) {
        return new MukbangVideoSummary(
                video.getTitle(),
                video.getCreator(),
                uploadedAgo(video.getUploadedAt()),
                compactCount(video.getLikes()),
                compactCount(video.getViews()),
                video.getThumbnailUrl(),
                video.getYoutubeUrl()
        );
    }

    /**
     * 업로드 이후 경과한 일수 기준 표시. 미래 시각은 오늘로, 주·월·년은 7·30·365일로 환산.
     */
    private String uploadedAgo(Instant uploadedAt) {
        Duration elapsed = Duration.between(uploadedAt, clock.instant());
        long days = elapsed.toDays();
        if (days <= 0) {
            return "오늘";
        }
        if (days < 7) {
            return days + "일 전";
        }
        if (days < 30) {
            return days / 7 + "주 전";
        }
        if (days < 365) {
            return days / 30 + "개월 전";
        }
        return days / 365 + "년 전";
    }

    /**
     * 횟수 표시. {@code null}은 0, 천 단위는 정수, 1만 이상 10만 미만은 필요한 경우 소수 첫째 자리까지 표시.
     */
    private String compactCount(Long count) {
        long value = count == null ? 0L : count;
        if (value >= 10_000) {
            double compact = value / 10_000.0;
            if (compact >= 10 || compact == Math.floor(compact)) {
                return (long) compact + "만";
            }
            return String.format("%.1f만", compact);
        }
        if (value >= 1_000) {
            return value / 1_000 + "천";
        }
        return Long.toString(value);
    }

    private String displayCategory(String code) {
        return foodOptionService.categoryName(code);
    }

    /**
     * 태그 → 요리 유형 → 카테고리 순으로 표시 이름 조회. 일치하는 이름이 없으면 원본 태그 유지.
     */
    private String displayTag(String tag) {
        String tagName = foodOptionService.tagName(tag);
        if (!tagName.isBlank()) {
            return tagName;
        }

        String cuisineTypeName = displayCuisineType(tag);
        if (!cuisineTypeName.isBlank()) {
            return cuisineTypeName;
        }

        String categoryName = displayCategory(tag);
        if (!categoryName.isBlank()) {
            return categoryName;
        }

        return tag;
    }

    private String displayCuisineType(String code) {
        return foodOptionService.cuisineTypeName(code);
    }

}
