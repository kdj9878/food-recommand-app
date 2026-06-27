package com.recommendfood.backend.food.internal;

import java.util.Date;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * 먹방 비디오 엔티티
 * 
 * @author dongjun Kang
 * @since: 2026-06-26
 */
@Entity
@Table(name = "mukbang_videos")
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
     * 먹방 비디오 제목
     */
    @Column(nullable = false, length = 50)
    private String title;

    /**
     * 먹방 비디오 제작자
     */
    @Column(nullable = false, length = 20)
    private String creator;

    /**
     * 업로드된 시간
     */
    @Column(name = "uploaded_at", nullable = false)
    private Date uploadedAt;

    /**
     * 좋아요 수
     */
    @Column(nullable = false, length = 30)
    private Long likes;

    /**
     * 조회수
     */
    @Column(nullable = false, length = 30)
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
}
