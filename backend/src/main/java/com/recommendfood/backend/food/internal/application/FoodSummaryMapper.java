package com.recommendfood.backend.food.internal.application;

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

    /**
     * 주어진 {@code Food} 객체를 기반으로 {@code FoodRecommendationSummary} 객체를 생성하는 메서드.
     *
     * @param food 요약 정보를 생성할 기준이 되는 {@code Food} 객체.
     *             이 객체에서 음식 ID, 요리 유형, 이름, 간략한 설명, 이미지 URL 정보를 추출한다.
     * @return 생성된 {@code FoodRecommendationSummary} 객체.
     *         {@code food} 객체의 속성을 기반으로 생성된 요약 정보가 포함된다.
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
     * 주어진 {@code Food} 객체를 기반으로 {@code FoodSummary} 객체를 생성하는 메서드.
     * <p>
     * 이 메서드는 음식 ID, 이름, 요리 유형, 카테고리, 간략한 설명, 본문 설명, 이미지 URL, 태그 목록,
     * 관련 영상, AI 레시피 정보를 추출하여 {@code FoodSummary} 객체로 변환한다.
     * </p>
     *
     * @param food 요약 정보를 생성할 기준이 되는 {@code Food} 객체.
     *             이 객체는 음식 관련 모든 주요 정보를 포함한다.
     * @return 생성된 {@code FoodSummary} 객체.
     *         {@code food} 객체의 정보를 기반으로 변환된 요약 정보가 포함된다.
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
                food.getVideos().stream()
                        .map(this::toMukbangVideoSummary)
                        .toList(),
                toAiRecipeSummary(food.getAiRecipe())
        );
    }

    /**
     * 주어진 {@code FoodAiRecipe} 객체를 기반으로 {@code AiRecipeSummary} 객체를 생성하는 메서드.
     * <p>
     * 이 메서드는 레시피 요약, 제공 인원, 조리 시간, 난이도, 소스 타입, 모델 이름,
     * 재료 요약, 조리 단계를 추출하여 {@code AiRecipeSummary} 객체로 변환한다.
     * </p>
     *
     * @param recipe 요약 정보를 생성할 기준이 되는 {@code FoodAiRecipe} 객체.
     *               이 객체는 AI 레시피 관련 주요 정보를 포함한다.
     *               {@code null}일 경우 결과는 {@code null}이다.
     * @return 생성된 {@code AiRecipeSummary} 객체.
     *         {@code recipe} 객체의 속성을 기반으로 변환된 요약 정보가 포함된다.
     *         입력이 {@code null}일 경우 {@code null}을 반환한다.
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
     * 주어진 {@code FoodAiRecipeIngredient} 객체를 기반으로 {@code AiRecipeIngredientSummary} 객체를 생성하는 메서드.
     * <p>
     * 이 메서드는 재료 이름과 양을 추출하여 {@code AiRecipeIngredientSummary} 객체로 변환한다.
     * </p>
     *
     * @param ingredient 재료 정보를 담고 있는 {@code FoodAiRecipeIngredient} 객체.
     *                   이 객체는 AI 레시피에서 필요한 재료 이름과 양을 포함한다.
     *                   {@code null}로 전달될 경우 {@link NullPointerException}이 발생할 수 있다.
     * @return 생성된 {@code AiRecipeIngredientSummary} 객체.
     *         {@code ingredient} 객체의 이름과 양을 기반으로 변환된 정보가 포함된다.
     */
    AiRecipeIngredientSummary toAiRecipeIngredientSummary(FoodAiRecipeIngredient ingredient) {
        return new AiRecipeIngredientSummary(
                ingredient.getName(),
                ingredient.getAmount()
        );
    }

    /**
     * 주어진 {@code MukbangVideo} 객체를 기반으로 {@code MukbangVideoSummary} 객체를 생성하는 메서드.
     * <p>
     * 이 메서드는 먹방 비디오의 제목, 제작자, 업로드 날짜, 좋아요 수, 조회수, 썸네일 URL, 유튜브 URL을
     * {@code MukbangVideoSummary} 객체로 변환하여 제공한다.
     * </p>
     *
     * @param video 요약 정보를 생성할 기준이 되는 {@code MukbangVideo} 객체.
     *              이 객체는 먹방 비디오 관련 주요 정보를 포함하고 있어야 한다.
     * @return 생성된 {@code MukbangVideoSummary} 객체.
     *         {@code video} 객체에서 추출한 정보를 기반으로 변환된 요약 정보가 포함된다.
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
     * 주어진 시간으로부터 현재까지의 경과 시간을 읽기 쉬운 텍스트 형식으로 반환한다.
     * <p>
     * 시간이 얼마나 흘렀는지를 "오늘", "XX일 전", "XX주 전", "XX개월 전", "XX년 전"의 형식으로 표현한다.
     * </p>
     *
     * @param uploadedAt 업로드된 시간을 나타내는 {@code Instant} 객체. 이 값과 현재 시점 간의 경과 시간을 계산한다.
     * @return 경과 시간을 표현한 문자열.
     *         예를 들어, 업로드된 시간이 오늘이라면 "오늘", 5일 전이라면 "5일 전"이 반환된다.
     */
    private String uploadedAgo(Instant uploadedAt) {
        Duration elapsed = Duration.between(uploadedAt, Instant.now());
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
     * 주어진 숫자를 축약된 형식의 문자열로 변환한다.
     * <p>
     * 숫자를 "만" 또는 "천" 단위로 축약하여 반환하고,
     * 10,000 이상의 값은 소수 부분을 포함하여 표현될 수 있다.
     * 예를 들어, 25,000은 "2.5만", 10,000은 "1만" 형태로 변환된다.
     * </p>
     *
     * @param count 축약할 숫자를 나타내는 {@code Long} 값.
     *              {@code null}인 경우 0으로 간주하여 처리된다.
     * @return 축약된 숫자를 표현하는 문자열.
     *         예: 25,000 -> "2.5만", 10,000 -> "1만", 1,000 -> "1천", 999 -> "999".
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

    /**
     * 주어진 코드에 해당하는 음식 카테고리 이름을 반환하는 메서드.
     * <p>
     * 코드가 유효한 경우 해당 카테고리의 이름을 반환하며,
     * 유효하지 않은 코드일 경우 빈 문자열("")을 반환한다.
     * </p>
     *
     * @param code 음식 카테고리를 나타내는 코드 값.
     * @return 코드에 해당하는 음식 카테고리 이름. 코드가 유효하지 않으면 빈 문자열을 반환한다.
     */
    private String displayCategory(String code) {
        return foodOptionService.categoryName(code);
    }

    /**
     * 주어진 태그에 해당하는 이름을 반환하는 메서드.
     * <p>
     * 태그가 음식 옵션, 요리 유형, 카테고리와 매핑되는 경우 해당 이름을 반환하며,
     * 어떠한 매핑도 존재하지 않을 경우 원래의 태그 값을 반환한다.
     * </p>
     *
     * @param tag 이름을 조회할 태그 값.
     * @return 태그와 매핑된 이름. 매핑이 없을 경우 원래 태그 값 반환.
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

    /**
     * 주어진 코드에 해당하는 요리 유형 이름을 반환하는 메서드.
     * <p>
     * 코드에 매핑된 요리 유형 이름을 반환하며, 코드가 유효하지 않을 경우 빈 문자열("")을 반환한다.
     * </p>
     *
     * @param code 요리 유형을 나타내는 코드 값.
     * @return 코드에 매핑된 요리 유형 이름. 코드가 유효하지 않으면 빈 문자열을 반환한다.
     */
    private String displayCuisineType(String code) {
        return foodOptionService.cuisineTypeName(code);
    }

}
