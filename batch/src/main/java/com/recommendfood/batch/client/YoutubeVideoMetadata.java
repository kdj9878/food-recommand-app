package com.recommendfood.batch.client;

import java.time.Instant;

public record YoutubeVideoMetadata(
        String videoId,
        String title,
        String creator,
        Instant uploadedAt,
        Long likes,
        Long views,
        String thumbnailUrl,
        String youtubeUrl
) {
}
