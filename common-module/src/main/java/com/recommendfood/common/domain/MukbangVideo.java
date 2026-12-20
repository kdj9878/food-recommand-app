package com.recommendfood.common.domain;

import java.time.Instant;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 먹방 비디오 엔티티
 * 
 * @author dongjun Kang
 * @since 2026-06-26
 */
@Entity
@Table(
        name = "mukbang_videos",
        indexes = {
                @Index(
                        name = "idx_mukbang_video_food_uploaded",
                        columnList = "food_id, youtube_age_restriction, uploaded_at, id"
                ),
                @Index(
                        name = "idx_mukbang_video_food_likes",
                        columnList = "food_id, youtube_age_restriction, likes, id"
                ),
                @Index(
                        name = "idx_mukbang_video_food_views",
                        columnList = "food_id, youtube_age_restriction, views, id"
                )
        },
        uniqueConstraints = @UniqueConstraint(
                name = "uk_mukbang_video_food_video_id",
                columnNames = {"food_id", "video_id"}
        )
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MukbangVideo {

    /**
     * 먹방 비디오 ID
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * 관련 음식
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "food_id", nullable = false)
    private Food food;

    /**
     * YouTube 비디오 ID
     */
    @Column(name = "video_id", nullable = false, length = 30)
    private String videoId;

    /**
     * 먹방 비디오 제목
     */
    @Column(nullable = false, length = 300)
    private String title;

    /**
     * 먹방 비디오 제작자
     */
    @Column(nullable = false, length = 100)
    private String creator;

    /**
     * 업로드된 시간
     */
    @Column(name = "uploaded_at", nullable = false)
    private Instant uploadedAt;

    /**
     * 좋아요 수
     */
    @Column
    private Long likes;

    /**
     * 조회수
     */
    @Column(nullable = false)
    private Long views;

    /**
     * 썸네일 URL
     */
    @Column(name = "thumbnail_url", nullable = false, length = 1000)
    private String thumbnailUrl;

    /**
     * 유튜브 URL
     */
    @Column(name = "youtube_url", nullable = false, length = 1000)
    private String youtubeUrl;

    /**
     * 마지막 수집 시간
     */
    @Column(name = "last_collected_at", nullable = false)
    private Instant lastCollectedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "youtube_age_restriction", nullable = false, length = 20)
    private YoutubeAgeRestriction youtubeAgeRestriction = YoutubeAgeRestriction.UNKNOWN;

    @Column(name = "safety_checked_at")
    private Instant safetyCheckedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "review_status", nullable = false, length = 20)
    private VideoReviewStatus reviewStatus = VideoReviewStatus.PENDING;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "review_note", length = 500)
    private String reviewNote;

    @Enumerated(EnumType.STRING)
    @Column(name = "screening_status", nullable = false, length = 20)
    private VideoScreeningStatus screeningStatus = VideoScreeningStatus.HOLD;

    @Column(name = "strict_search_matched_at")
    private Instant strictSearchMatchedAt;

    @Column(name = "strict_search_query", length = 200)
    private String strictSearchQuery;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    /** 시간 유효성 검사를 제외한 구조적 노출 조건. 앱 응답은 cutoff를 받는 메서드 사용. */
    public boolean isPublishable() {
        return isPublishable(Instant.MIN);
    }

    /**
     * 수동 차단·연령 제한을 제외하고 유효한 자동 선별 또는 수동 승인을 가진 영상만 노출.
     *
     * @param cutoff 연령 제한 확인·strict 발견 근거의 유효 시작 시각, 포함
     * @return 수동 승인은 strict 근거를 대체하지만 최신 연령 제한 확인은 항상 필요
     */
    public boolean isPublishable(Instant cutoff) {
        Objects.requireNonNull(cutoff);
        return reviewStatus != VideoReviewStatus.BLOCKED
                && youtubeAgeRestriction == YoutubeAgeRestriction.NOT_RESTRICTED
                && safetyCheckedAt != null && !safetyCheckedAt.isBefore(cutoff)
                && (reviewStatus == VideoReviewStatus.APPROVED
                    || (screeningStatus == VideoScreeningStatus.PASS
                        && strictSearchMatchedAt != null && !strictSearchMatchedAt.isBefore(cutoff)));
    }

    /**
     * 해당 음식의 strict 검색 응답에 실제 포함된 영상의 근거만 기록.
     *
     * @param query 실제 사용한 검색어, 1~200자
     * @param matchedAt UTC 검색 응답 확인 시각
     */
    public void recordStrictSearchMatch(String query, Instant matchedAt) {
        if (query == null || query.isBlank() || query.length() > 200) {
            throw new IllegalArgumentException("Strict search query must contain 1 to 200 characters.");
        }
        this.strictSearchQuery = query;
        this.strictSearchMatchedAt = Objects.requireNonNull(matchedAt);
        updateScreeningStatus();
    }

    private void updateScreeningStatus() {
        screeningStatus = youtubeAgeRestriction == YoutubeAgeRestriction.NOT_RESTRICTED
                && safetyCheckedAt != null && strictSearchMatchedAt != null
                ? VideoScreeningStatus.PASS : VideoScreeningStatus.HOLD;
    }

    /**
     * 외부 연령 제한 조회 결과 기록. 제한 또는 미확인으로 변경되면 기존 승인을 취소한다.
     *
     * @param restriction 외부 조회 결과. 누락·응답 미반환은 UNKNOWN
     * @param checkedAt UTC 조회 시각
     */
    public void updateAgeRestriction(YoutubeAgeRestriction restriction, Instant checkedAt) {
        this.youtubeAgeRestriction = Objects.requireNonNull(restriction);
        this.safetyCheckedAt = Objects.requireNonNull(checkedAt);
        if (restriction != YoutubeAgeRestriction.NOT_RESTRICTED) {
            invalidateApproval();
        }
        updateScreeningStatus();
    }

    /**
     * 운영자의 실제 콘텐츠 검수 결과 기록. 제한·미확인 영상은 승인할 수 없다.
     *
     * @param status 검수 상태
     * @param note 개인정보를 제외한 검수 근거, 공백 제외 1~500자
     * @param at UTC 검수 시각
     * @throws IllegalArgumentException 검수 근거가 없거나 너무 긴 경우
     * @throws IllegalStateException 연령 제한 확인 없이 승인하는 경우
     */
    public void review(VideoReviewStatus status, String note, Instant at) {
        Objects.requireNonNull(status);
        Objects.requireNonNull(at);
        if (note == null || note.isBlank() || note.length() > 500) {
            throw new IllegalArgumentException("Review note must contain 1 to 500 characters.");
        }
        if (status == VideoReviewStatus.APPROVED
                && (youtubeAgeRestriction != YoutubeAgeRestriction.NOT_RESTRICTED || safetyCheckedAt == null)) {
            throw new IllegalStateException("YouTube age restriction must be checked before approval.");
        }
        this.reviewStatus = status;
        this.reviewNote = note.strip();
        this.reviewedAt = at;
    }

    private void invalidateApproval() {
        if (reviewStatus == VideoReviewStatus.APPROVED) {
            reviewStatus = VideoReviewStatus.PENDING;
            reviewedAt = null;
            reviewNote = null;
        }
    }

    /**
     * 음식과 YouTube 영상 식별자로 먹방 영상 엔티티를 초기화한다.
     *
     * @param food 영상과 연결할 음식
     * @param videoId YouTube 영상 식별자
     */
    private MukbangVideo(Food food, String videoId) {
        this.food = food;
        this.videoId = videoId;
    }

    /**
     * 음식과 연결된 신규 먹방 영상 엔티티를 생성한다.
     *
     * @param food 영상과 연결할 음식
     * @param videoId YouTube 영상 식별자
     * @return 메타데이터 수집 전 신규 먹방 영상
     */
    public static MukbangVideo create(Food food, String videoId) {
        return new MukbangVideo(food, videoId);
    }

    /**
     * 외부 수집 결과로 변경 가능한 영상 메타데이터를 갱신한다.
     *
     * @param title 영상 제목
     * @param creator 영상 제작자 이름
     * @param uploadedAt YouTube 업로드 시각
     * @param likes 좋아요 수
     * @param views 조회 수, {@code null}이면 {@code 0}
     * @param thumbnailUrl 영상 썸네일 URL
     * @param youtubeUrl YouTube 영상 URL
     * @param collectedAt 메타데이터를 마지막으로 수집한 시각
     */
    public void updateMetadata(
            String title,
            String creator,
            Instant uploadedAt,
            Long likes,
            Long views,
            String thumbnailUrl,
            String youtubeUrl,
            Instant collectedAt
    ) {
        if (!Objects.equals(this.title, title) || !Objects.equals(this.creator, creator)
                || !Objects.equals(this.thumbnailUrl, thumbnailUrl) || !Objects.equals(this.youtubeUrl, youtubeUrl)) {
            // 검수한 표시 콘텐츠 변경 시 재검수 필요
            invalidateApproval();
            strictSearchMatchedAt = null;
            strictSearchQuery = null;
            screeningStatus = VideoScreeningStatus.HOLD;
        }
        this.title = title;
        this.creator = creator;
        this.uploadedAt = uploadedAt;
        this.likes = likes;
        this.views = views == null ? 0L : views;
        this.thumbnailUrl = thumbnailUrl;
        this.youtubeUrl = youtubeUrl;
        this.lastCollectedAt = collectedAt;
    }
}
