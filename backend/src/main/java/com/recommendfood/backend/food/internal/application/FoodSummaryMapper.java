package com.recommendfood.backend.food.internal.application;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Component;

import com.recommendfood.backend.food.internal.records.FoodRecommendationSummary;
import com.recommendfood.backend.food.FoodSummary;
import com.recommendfood.backend.food.MukbangVideoSummary;
import com.recommendfood.common.domain.Food;
import com.recommendfood.common.domain.MukbangVideo;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
class FoodSummaryMapper {

    private final FoodOptionService foodOptionService;

    FoodRecommendationSummary toRecommendationSummary(Food food) {
        return new FoodRecommendationSummary(
                food.getId(),
                displayCountry(food.getCountry()),
                food.getName(),
                food.getShortDescription(),
                food.getImageUrl()
        );
    }

    FoodSummary toSummary(Food food) {
        return new FoodSummary(
                food.getId(),
                food.getName(),
                displayCountry(food.getCountry()),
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
                List.copyOf(food.getRecipeSteps())
        );
    }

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
     * 태그가 음식 옵션, 나라, 카테고리와 매핑되는 경우 해당 이름을 반환하며,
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

        String countryName = displayCountry(tag);
        if (!countryName.isBlank()) {
            return countryName;
        }

        String categoryName = displayCategory(tag);
        if (!categoryName.isBlank()) {
            return categoryName;
        }

        return tag;
    }

    /**
     * 주어진 코드에 해당하는 나라 이름을 반환하는 메서드.
     * <p>
     * 코드에 매핑된 나라 이름을 반환하며, 코드가 유효하지 않을 경우 빈 문자열("")을 반환한다.
     * </p>
     *
     * @param code 나라를 나타내는 코드 값.
     * @return 코드에 매핑된 나라 이름. 코드가 유효하지 않으면 빈 문자열을 반환한다.
     */
    private String displayCountry(String code) {
        return foodOptionService.countryName(code);
    }

}
