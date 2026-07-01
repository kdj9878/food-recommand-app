package com.recommendfood.backend.likes.internal.domain;

import java.time.LocalDateTime;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 좋아요 한 음식
 * 
 * @author dongjun Kang
 * @since: 2026-06-26
 */
@Entity
@Table(
        name = "liked_foods",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_liked_food_member_food",
                columnNames = {"member_id", "food_id"}
        )
)
@Getter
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
    private UUID memberId;

    /**
     * 음식 ID
     */
    @Column(nullable = false)
    private Long foodId;

    /**
     * 좋아요 생성 시간
     */
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private LikedFood(UUID memberId, Long foodId) {
        this.memberId = memberId;
        this.foodId = foodId;
    }

    public static LikedFood create(UUID memberId, Long foodId) {
        return new LikedFood(memberId, foodId);
    }
}
