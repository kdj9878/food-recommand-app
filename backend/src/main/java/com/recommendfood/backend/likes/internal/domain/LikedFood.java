package com.recommendfood.backend.likes.internal.domain;

import java.time.LocalDateTime;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 좋아요 한 음식
 * 
 * @author dongjun Kang
 * @since 2026-06-26
 */
@Entity
@Table(
        name = "liked_foods",
        indexes = @Index(
                name = "idx_liked_food_member_created",
                columnList = "member_id, created_at, id"
        ),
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

    /**
     * 회원과 음식 식별자로 좋아요 엔티티를 초기화한다.
     *
     * @param memberId 좋아요를 등록한 회원 식별자
     * @param foodId 좋아요를 등록한 음식 식별자
     */
    private LikedFood(UUID memberId, Long foodId) {
        this.memberId = memberId;
        this.foodId = foodId;
    }

    /**
     * 신규 음식 좋아요 엔티티를 생성한다.
     *
     * @param memberId 좋아요를 등록한 회원 식별자
     * @param foodId 좋아요를 등록한 음식 식별자
     * @return 생성된 음식 좋아요 엔티티
     */
    public static LikedFood create(UUID memberId, Long foodId) {
        return new LikedFood(memberId, foodId);
    }
}
