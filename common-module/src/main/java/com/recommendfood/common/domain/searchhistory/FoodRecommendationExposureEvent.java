package com.recommendfood.common.domain.searchhistory;

import static java.util.Objects.requireNonNull;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.domain.Persistable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;

/**
 * 회원에게 노출된 추천 음식과 이후 선택 여부를 함께 보존하는 품질 이벤트다.
 */
@Entity
@Table(
        name = "food_recommendation_exposure_events",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_food_recommendation_exposure_position",
                        columnNames = {"exposure_id", "position"}
                ),
                @UniqueConstraint(
                        name = "uk_food_recommendation_selection_member_event",
                        columnNames = {"member_id", "selection_event_id"}
                )
        },
        indexes = {
                @Index(
                        name = "idx_food_recommendation_exposure_member_time",
                        columnList = "member_id, exposed_at"
                ),
                @Index(
                        name = "idx_food_recommendation_exposure_quality",
                        columnList = "exposed_at, selected_at"
                )
        }
)
@Getter
public class FoodRecommendationExposureEvent implements Persistable<UUID> {

    @Id
    private UUID id;

    @Transient
    private boolean newEntity = true;

    @Column(name = "exposure_id", nullable = false, updatable = false)
    private UUID exposureId;

    @Column(name = "member_id", nullable = false, updatable = false)
    private UUID memberId;

    @Column(name = "food_id", nullable = false, updatable = false)
    private long foodId;

    @Column(nullable = false, updatable = false)
    private int position;

    @Column(name = "policy_version", nullable = false, updatable = false, length = 30)
    private String policyVersion;

    @Column(name = "exposed_at", nullable = false, updatable = false)
    private Instant exposedAt;

    @Column(name = "selection_event_id")
    private UUID selectionEventId;

    @Column(name = "selected_at")
    private Instant selectedAt;

    protected FoodRecommendationExposureEvent() {
    }

    /**
     * 추천 음식 한 건의 노출 이벤트를 생성한다.
     */
    public static FoodRecommendationExposureEvent create(
            UUID exposureId,
            UUID memberId,
            long foodId,
            int position,
            String policyVersion,
            Instant exposedAt
    ) {
        if (foodId < 1) {
            throw new IllegalArgumentException("음식 ID는 1 이상이어야 합니다.");
        }
        if (position < 0) {
            throw new IllegalArgumentException("추천 노출 위치는 0 이상이어야 합니다.");
        }
        if (policyVersion == null || policyVersion.isBlank()) {
            throw new IllegalArgumentException("검색 점수 정책 버전이 필요합니다.");
        }
        FoodRecommendationExposureEvent event =
                new FoodRecommendationExposureEvent();
        event.id = UUID.randomUUID();
        event.exposureId = requireNonNull(exposureId, "추천 노출 ID가 필요합니다.");
        event.memberId = requireNonNull(memberId, "회원 ID가 필요합니다.");
        event.foodId = foodId;
        event.position = position;
        event.policyVersion = policyVersion.strip();
        event.exposedAt = requireNonNull(exposedAt, "추천 노출 시각이 필요합니다.");
        return event;
    }

    /**
     * 노출된 추천 음식에 선택 이벤트를 연결한다.
     */
    public void select(UUID eventId, Instant occurredAt) {
        UUID requiredEventId = requireNonNull(eventId, "선택 이벤트 ID가 필요합니다.");
        Instant requiredOccurredAt = requireNonNull(
                occurredAt,
                "추천 선택 시각이 필요합니다."
        );
        if (selectionEventId != null && !selectionEventId.equals(requiredEventId)) {
            throw new IllegalStateException("이미 다른 선택 이벤트가 연결된 추천입니다.");
        }
        selectionEventId = requiredEventId;
        selectedAt = requiredOccurredAt;
    }

    @Override
    public boolean isNew() {
        return newEntity;
    }

    @PostLoad
    @PostPersist
    private void markNotNew() {
        newEntity = false;
    }
}
