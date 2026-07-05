package com.recommendfood.backend.food.internal.application;

import org.springframework.stereotype.Component;

import com.recommendfood.backend.food.FoodSummary;
import com.recommendfood.backend.food.MukbangVideoSummary;
import com.recommendfood.backend.food.internal.records.FoodResponse;
import com.recommendfood.backend.food.internal.records.MukbangVideoResponse;

@Component
public class FoodResponseMapper {

    public FoodResponse toResponse(FoodSummary food) {
        return new FoodResponse(
                food.id(),
                food.name(),
                food.country(),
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
