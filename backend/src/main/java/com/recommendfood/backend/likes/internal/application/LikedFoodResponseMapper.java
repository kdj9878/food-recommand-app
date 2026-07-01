package com.recommendfood.backend.likes.internal.application;

import org.springframework.stereotype.Component;

import com.recommendfood.backend.food.FoodSummary;
import com.recommendfood.backend.food.MukbangVideoSummary;
import com.recommendfood.backend.likes.internal.records.LikedFoodMukbangVideoResponse;
import com.recommendfood.backend.likes.internal.records.LikedFoodResponse;

@Component
public class LikedFoodResponseMapper {

    public LikedFoodResponse toResponse(FoodSummary food) {
        return new LikedFoodResponse(
                food.id(),
                food.name(),
                food.category(),
                food.shortDescription(),
                food.description(),
                food.imageUrl(),
                food.tags(),
                food.videos().stream()
                        .map(this::toResponse)
                        .toList(),
                food.recipeSteps()
        );
    }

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
