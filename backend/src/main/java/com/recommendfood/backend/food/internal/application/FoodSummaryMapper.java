package com.recommendfood.backend.food.internal.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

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
import com.recommendfood.common.localization.ContentLanguage;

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
                toMukbangVideoSummaries(food, ContentLanguage.KOREAN),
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
        return toMukbangVideoSummary(video, ContentLanguage.KOREAN);
    }

    /**
     * 공개 가능한 원본 영상을 표시 언어의 메타데이터로 변환한다.
     *
     * <p>{@link MukbangVideo#isPublishable(Instant)}에 현재 시각 기준 30일 경계를 전달한다.
     * 영상의 원래 순서는 유지하며 정렬·페이징은 수행하지 않는다.</p>
     *
     * @param food 영상이 연결된 음식
     * @param language 경과 시간과 횟수의 표시 언어. 일본어 이외의 값과 null은 한국어
     * @return 심사·증거 유효기간 조건을 통과한 영상. 제목·제작자·URL은 원문 유지하며 해당 영상이 없으면 빈 목록
     */
    List<MukbangVideoSummary> toMukbangVideoSummaries(Food food, ContentLanguage language) {
        Instant cutoff = videoEvidenceCutoff();
        return food.getVideos().stream().filter(video -> video.isPublishable(cutoff))
                .map(video -> toMukbangVideoSummary(video, language)).toList();
    }

    /**
     * 영상 원문은 보존하고 앱 표시 언어로 경과 시간과 횟수를 구성한다.
     *
     * <p>공개 여부를 검사하지 않는 변환 메서드이므로 호출자가 공개 조건을 먼저 적용해야 한다.</p>
     *
     * @param video 호출자가 공개 조건을 검사한 영상
     * @param language 표시 언어. 일본어 이외의 값과 null은 기존 한국어 형식 사용
     * @return 원본 제목·제작자·URL과 언어별 표시 메타데이터
     */
    MukbangVideoSummary toMukbangVideoSummary(MukbangVideo video, ContentLanguage language) {
        return new MukbangVideoSummary(
                video.getTitle(),
                video.getCreator(),
                uploadedAgo(video.getUploadedAt(), language),
                compactCount(video.getLikes(), language),
                compactCount(video.getViews(), language),
                video.getThumbnailUrl(),
                video.getYoutubeUrl()
        );
    }

    /**
     * 업로드 이후 경과한 일수 기준 표시. 미래 시각은 오늘로, 주·월·년은 7·30·365일로 환산.
     *
     * @param uploadedAt 영상의 UTC 업로드 시각
     * @param language 표시 언어. 일본어 이외의 값과 null은 한국어
     * @return 주입한 Clock 기준 경과 시간의 한국어 또는 일본어 문구
     */
    private String uploadedAgo(Instant uploadedAt, ContentLanguage language) {
        Duration elapsed = Duration.between(uploadedAt, clock.instant());
        long days = elapsed.toDays();
        boolean japanese = language == ContentLanguage.JAPANESE;
        if (days <= 0) {
            return japanese ? "今日" : "오늘";
        }
        if (days < 7) {
            return days + (japanese ? "日前" : "일 전");
        }
        if (days < 30) {
            return days / 7 + (japanese ? "週間前" : "주 전");
        }
        if (days < 365) {
            return days / 30 + (japanese ? "か月前" : "개월 전");
        }
        return days / 365 + (japanese ? "年前" : "년 전");
    }

    /**
     * 횟수 표시. {@code null}은 0, 천 단위는 정수, 1만 이상 10만 미만은 필요한 경우 소수 첫째 자리까지 표시.
     *
     * @param count 좋아요 또는 조회 수. null은 0
     * @param language 표시 언어. 일본어는 千·万, 그 외의 값과 null은 천·만 단위
     * @return 축약한 횟수 문자열. 일본어 소수점은 실행 환경의 기본 로케일과 관계없이 점으로 표시
     */
    private String compactCount(Long count, ContentLanguage language) {
        long value = count == null ? 0L : count;
        boolean japanese = language == ContentLanguage.JAPANESE;
        String tenThousand = japanese ? "万" : "만";
        if (value >= 10_000) {
            double compact = value / 10_000.0;
            if (compact >= 10 || compact == Math.floor(compact)) {
                return (long) compact + tenThousand;
            }
            return (japanese ? String.format(Locale.JAPAN, "%.1f", compact)
                    : String.format("%.1f", compact)) + tenThousand;
        }
        if (value >= 1_000) {
            return value / 1_000 + (japanese ? "千" : "천");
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
