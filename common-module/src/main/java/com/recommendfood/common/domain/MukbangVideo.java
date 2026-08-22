package com.recommendfood.common.domain;

import java.time.Instant;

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
                        columnList = "food_id, uploaded_at, id"
                ),
                @Index(
                        name = "idx_mukbang_video_food_likes",
                        columnList = "food_id, likes, id"
                ),
                @Index(
                        name = "idx_mukbang_video_food_views",
                        columnList = "food_id, views, id"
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
