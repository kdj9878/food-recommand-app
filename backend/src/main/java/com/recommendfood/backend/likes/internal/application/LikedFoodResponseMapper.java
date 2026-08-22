package com.recommendfood.backend.likes.internal.application;

import org.springframework.stereotype.Component;

import com.recommendfood.backend.food.FoodSummary;
import com.recommendfood.backend.food.MukbangVideoSummary;
import com.recommendfood.backend.likes.internal.records.LikedFoodMukbangVideoResponse;
import com.recommendfood.backend.likes.internal.records.LikedFoodResponse;

@Component
public class LikedFoodResponseMapper {

    /**
     * 주어진 {@link FoodSummary} 객체를 기반으로 {@link LikedFoodResponse} 객체를 생성하여 반환한다.
     *
     * @param food 변환할 {@link FoodSummary} 객체
     * @return 변환된 {@link LikedFoodResponse} 객체
     */
    public LikedFoodResponse toResponse(FoodSummary food) {
        return new LikedFoodResponse(
                food.id(),
                food.name(),
                food.cuisineType(),
                food.category(),
                food.shortDescription(),
                food.description(),
                food.imageUrl(),
                food.tags(),
                food.videos().stream()
                        .map(this::toResponse)
                        .toList()
        );
    }

    /**
     * 주어진 {@link MukbangVideoSummary} 객체를 기반으로 {@link LikedFoodMukbangVideoResponse} 객체를 생성하여 반환한다.
     *
     * @param video 변환할 {@link MukbangVideoSummary} 객체
     * @return 변환된 {@link LikedFoodMukbangVideoResponse} 객체
     */
    private LikedFoodMukbangVideoResponse toResponse(MukbangVideoSummary video) {
        return new LikedFoodMukbangVideoResponse(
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
