package com.recommendfood.backend.food;

import org.springframework.stereotype.Component;

@Component
public class FoodResponseMapper {

    public FoodResponse toResponse(FoodSummary food) {
        return new FoodResponse(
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
