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

@Component
class FoodSummaryMapper {

    FoodRecommendationSummary toRecommendationSummary(Food food) {
        return new FoodRecommendationSummary(
                food.getId(),
                food.getCategory(),
                food.getName(),
                food.getShortDescription(),
                food.getImageUrl()
        );
    }

    FoodSummary toSummary(Food food) {
        return new FoodSummary(
                food.getId(),
                food.getName(),
                food.getCategory(),
                food.getShortDescription(),
                food.getDescription(),
                food.getImageUrl(),
                List.copyOf(food.getTags()),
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
}
