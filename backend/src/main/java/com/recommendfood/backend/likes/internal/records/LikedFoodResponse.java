package com.recommendfood.backend.likes.internal.records;

import java.util.List;

public record LikedFoodResponse(
        long id,
        String name,
        String cuisineType,
        String category,
        String shortDescription,
        String description,
        String imageUrl,
        List<String> tags,
        List<LikedFoodMukbangVideoResponse> videos
) {
}
