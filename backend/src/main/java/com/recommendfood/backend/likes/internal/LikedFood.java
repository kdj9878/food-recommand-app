package com.recommendfood.backend.likes.internal;

import java.time.LocalDateTime;

import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * 좋아요 한 음식
 * 
 * @author dongjun Kang
 * @since: 2026-06-26
 */
@Entity
@Table(name = "liked_foods")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LikedFood {

    /**
     * 좋아요 ID
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * 회원 ID
     */
    @Column(nullable = false)
    private Long memberId;

    /**
     * 음식 ID
     */
    @Column(nullable = false)
    private Long foodId;

    /**
     * 좋아요 생성 시간
     */
    @CreationTimestamp
    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
