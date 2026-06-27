package com.recommendfood.backend.food;

public record MukbangVideoSummary(
        String title,
        String creator,
        String uploadedAgo,
        String likes,
        String views,
        String thumbnailUrl,
        String videoUrl
) {
}
