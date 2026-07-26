package com.recommendfood.common.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MukbangVideoTest {

    @DisplayName("먹방 영상 메타데이터를 갱신한다")
    @Test
    void updatesMetadata() {
        Food food = Food.create(
                "라멘", "Ramen", "일식", "면",
                "진한 국물 면요리", "일본식 면요리", List.of("면")
        );
        MukbangVideo video = MukbangVideo.create(food, "video-id");
        Instant uploadedAt = Instant.parse("2026-07-01T10:00:00Z");
        Instant collectedAt = Instant.parse("2026-07-26T10:00:00Z");

        video.updateMetadata(
                "라멘 먹방",
                "먹방 채널",
                uploadedAt,
                120L,
                1000L,
                "https://example.com/thumbnail.jpg",
                "https://youtube.com/watch?v=video-id",
                collectedAt
        );

        assertThat(video.getFood()).isSameAs(food);
        assertThat(video.getVideoId()).isEqualTo("video-id");
        assertThat(video.getTitle()).isEqualTo("라멘 먹방");
        assertThat(video.getCreator()).isEqualTo("먹방 채널");
        assertThat(video.getUploadedAt()).isEqualTo(uploadedAt);
        assertThat(video.getLikes()).isEqualTo(120L);
        assertThat(video.getViews()).isEqualTo(1000L);
        assertThat(video.getThumbnailUrl()).isEqualTo("https://example.com/thumbnail.jpg");
        assertThat(video.getYoutubeUrl()).isEqualTo("https://youtube.com/watch?v=video-id");
        assertThat(video.getLastCollectedAt()).isEqualTo(collectedAt);
    }

    @DisplayName("조회수가 없으면 0으로 저장한다")
    @Test
    void defaultsNullViewsToZero() {
        MukbangVideo video = MukbangVideo.create(null, "video-id");

        video.updateMetadata(
                "제목", "채널", Instant.EPOCH, null, null,
                "thumbnail", "youtube", Instant.EPOCH
        );

        assertThat(video.getLikes()).isNull();
        assertThat(video.getViews()).isZero();
    }
}
