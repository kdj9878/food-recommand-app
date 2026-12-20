package com.recommendfood.common.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MukbangVideoTest {
    private static final Instant NOW = Instant.parse("2026-12-19T00:00:00Z");

    @Test
    void strictMatchAndRestrictionCheckAutomaticallyPublishWithoutManualApproval() {
        var video = MukbangVideo.create(null, "id");
        metadata(video, "title", "creator", "thumb", "url");
        video.recordStrictSearchMatch("밥 먹방", NOW);
        assertThat(video.getScreeningStatus()).isEqualTo(VideoScreeningStatus.HOLD);
        assertThat(video.isPublishable(NOW)).isFalse();
        video.updateAgeRestriction(YoutubeAgeRestriction.NOT_RESTRICTED, NOW);
        assertThat(video.getScreeningStatus()).isEqualTo(VideoScreeningStatus.PASS);
        assertThat(video.getReviewStatus()).isEqualTo(VideoReviewStatus.PENDING);
        assertThat(video.isPublishable(NOW)).isTrue();
        assertThat(video.isPublishable(NOW.plusNanos(1))).isFalse();
        video.review(VideoReviewStatus.BLOCKED, "reported", NOW);
        video.recordStrictSearchMatch("밥 먹방", NOW.plusSeconds(1));
        video.updateAgeRestriction(YoutubeAgeRestriction.NOT_RESTRICTED, NOW.plusSeconds(1));
        assertThat(video.isPublishable(NOW)).isFalse();
    }

    @Test
    void strictEvidenceExpiryAndAgeCheckExpiryAreIndependent() {
        var video = MukbangVideo.create(null, "id");
        metadata(video, "title", "creator", "thumb", "url");
        video.updateAgeRestriction(YoutubeAgeRestriction.NOT_RESTRICTED, NOW);
        video.recordStrictSearchMatch("밥 먹방", NOW.minusSeconds(1));
        assertThat(video.isPublishable(NOW)).isFalse();
        video.recordStrictSearchMatch("밥 먹방", NOW);
        assertThat(video.isPublishable(NOW)).isTrue();
        video.updateAgeRestriction(YoutubeAgeRestriction.UNKNOWN, NOW);
        assertThat(video.getScreeningStatus()).isEqualTo(VideoScreeningStatus.HOLD);
        assertThat(video.isPublishable(NOW)).isFalse();
        video.updateAgeRestriction(YoutubeAgeRestriction.RESTRICTED, NOW);
        assertThat(video.isPublishable(NOW)).isFalse();
        video.updateAgeRestriction(YoutubeAgeRestriction.NOT_RESTRICTED, NOW.minusSeconds(1));
        assertThat(video.isPublishable(NOW)).isFalse();
        video.review(VideoReviewStatus.APPROVED, "manual", NOW);
        assertThat(video.isPublishable(NOW)).isFalse();
    }

    @Test
    void changedMetadataClearsAutomaticEvidenceAndCannotPassUntilRediscovered() {
        var video = MukbangVideo.create(null, "id");
        metadata(video, "title", "creator", "thumb", "url");
        video.updateAgeRestriction(YoutubeAgeRestriction.NOT_RESTRICTED, NOW);
        video.recordStrictSearchMatch("밥 먹방", NOW);
        metadata(video, "new title", "creator", "thumb", "url");
        assertThat(video.getStrictSearchMatchedAt()).isNull();
        assertThat(video.getStrictSearchQuery()).isNull();
        assertThat(video.getScreeningStatus()).isEqualTo(VideoScreeningStatus.HOLD);
        video.updateAgeRestriction(YoutubeAgeRestriction.NOT_RESTRICTED, NOW);
        assertThat(video.isPublishable(NOW)).isFalse();
        for (String query : new String[] {null, " ", "a".repeat(201)}) {
            assertThatThrownBy(() -> video.recordStrictSearchMatch(query, NOW)).isInstanceOf(IllegalArgumentException.class);
        }
        video.recordStrictSearchMatch("a".repeat(200), NOW);
        assertThat(video.isPublishable(NOW)).isTrue();
    }

    @Test
    void startsUnknownAndPendingAndRequiresExplicitReview() {
        var video = MukbangVideo.create(null, "id");
        assertThat(video.getYoutubeAgeRestriction()).isEqualTo(YoutubeAgeRestriction.UNKNOWN);
        assertThat(video.getReviewStatus()).isEqualTo(VideoReviewStatus.PENDING);
        assertThat(video.isPublishable()).isFalse();
        assertThatThrownBy(() -> video.review(VideoReviewStatus.APPROVED, "verified", NOW))
                .isInstanceOf(IllegalStateException.class);
        video.updateAgeRestriction(YoutubeAgeRestriction.NOT_RESTRICTED, NOW);
        assertThat(video.isPublishable()).isFalse();
        video.review(VideoReviewStatus.APPROVED, "verified", NOW);
        assertThat(video.isPublishable()).isTrue();
        assertThat(video.getReviewedAt()).isEqualTo(NOW);
        assertThat(video.getReviewNote()).isEqualTo("verified");
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(value = YoutubeAgeRestriction.class, names = {"UNKNOWN", "RESTRICTED"})
    void cancelsApprovalWhenRestrictionIsNotClear(YoutubeAgeRestriction restriction) {
        var video = approved();
        video.updateAgeRestriction(restriction, NOW.plusSeconds(1));
        assertThat(video.getReviewStatus()).isEqualTo(VideoReviewStatus.PENDING);
        assertThat(video.getReviewNote()).isNull();
        assertThat(video.getReviewedAt()).isNull();
        assertThat(video.isPublishable()).isFalse();
        assertThatThrownBy(() -> video.review(VideoReviewStatus.APPROVED, "verified", NOW))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void neverClearsManualBlockOnRecollection() {
        var video = approved();
        video.review(VideoReviewStatus.BLOCKED, "alcohol", NOW);
        video.updateAgeRestriction(YoutubeAgeRestriction.RESTRICTED, NOW);
        video.updateAgeRestriction(YoutubeAgeRestriction.NOT_RESTRICTED, NOW);
        metadata(video, "new title", "new creator", "new thumbnail", "new url");
        assertThat(video.isPublishable()).isFalse();
        assertThat(video.getReviewStatus()).isEqualTo(VideoReviewStatus.BLOCKED);
        assertThat(video.getReviewNote()).isEqualTo("alcohol");
    }

    @Test
    void statisticsRefreshKeepsApprovalButDisplayedContentChangesInvalidateIt() {
        var video = approved();
        metadata(video, "title", "creator", "thumb", "url");
        assertThat(video.isPublishable()).isTrue();
        video.updateAgeRestriction(YoutubeAgeRestriction.NOT_RESTRICTED, NOW.plusSeconds(1));
        assertThat(video.isPublishable()).isTrue();
        for (int field = 0; field < 4; field++) {
            video = approved();
            metadata(video, field == 0 ? "changed" : "title", field == 1 ? "changed" : "creator",
                    field == 2 ? "changed" : "thumb", field == 3 ? "changed" : "url");
            assertThat(video.getReviewStatus()).isEqualTo(VideoReviewStatus.PENDING);
        }
    }

    @Test
    void validatesReviewNotesAndAllowsPendingDecision() {
        var video = approved();
        for (String note : new String[] {null, " ", "a".repeat(501)}) {
            assertThatThrownBy(() -> video.review(VideoReviewStatus.BLOCKED, note, NOW))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        video.review(VideoReviewStatus.PENDING, "  recheck  ", NOW);
        assertThat(video.getReviewNote()).isEqualTo("recheck");
        assertThat(video.isPublishable()).isFalse();
        video.review(VideoReviewStatus.BLOCKED, "a".repeat(500), NOW);
        assertThat(video.getReviewNote()).hasSize(500);
    }

    private MukbangVideo approved() {
        var video = MukbangVideo.create(null, "id");
        metadata(video, "title", "creator", "thumb", "url");
        video.updateAgeRestriction(YoutubeAgeRestriction.NOT_RESTRICTED, NOW);
        video.review(VideoReviewStatus.APPROVED, "verified", NOW);
        return video;
    }

    private void metadata(MukbangVideo video, String title, String creator, String thumb, String url) {
        video.updateMetadata(title, creator, NOW, 20L, 100L, thumb, url, NOW);
    }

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
