package com.recommendfood.backend.likes.internal.records;

public record LikedFoodMukbangVideoResponse(
        String title,
        String creator,
        String uploadedAgo,
        String likes,
        String views,
        String thumbnailUrl,
        String videoUrl
) {
}
