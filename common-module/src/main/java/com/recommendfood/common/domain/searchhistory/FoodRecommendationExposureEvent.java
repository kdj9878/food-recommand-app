package com.recommendfood.common.domain.searchhistory;

import static java.util.Objects.requireNonNull;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.domain.Persistable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
                        columnList = "policy_version, recommendation_type, exposed_at"
                ),
                @Index(
                        name = "idx_food_recommendation_exposure_retention",
                        columnList = "exposed_at, id"
                ),
                @Index(
                        name = "idx_food_recommendation_exposure_member_food_selected",
                        columnList = "member_id, food_id, selected_at"
                ),
                @Index(
                        name = "idx_food_recommendation_exposure_member_selected",
                        columnList = "member_id, selected_at, id"
                )
        }
)
@Getter
public class FoodRecommendationExposureEvent implements Persistable<UUID> {

    /**
     * 서버가 생성한 추천 노출 항목 식별자
     */
    @Id
    private UUID id;

    /**
     * 애플리케이션 할당 ID를 가진 엔티티의 신규 여부
     */
    @Transient
    private boolean newEntity = true;

    /**
     * 한 번의 추천 응답에 포함된 항목을 묶는 노출 식별자
     */
    @Column(name = "exposure_id", nullable = false, updatable = false)
    private UUID exposureId;

    /**
     * 추천 결과를 받은 회원 식별자
     */
    @Column(name = "member_id", nullable = false, updatable = false)
    private UUID memberId;

    /**
     * 추천 결과에 노출된 음식 식별자
     */
    @Column(name = "food_id", nullable = false, updatable = false)
    private long foodId;

    /**
     * 추천 응답에서 음식이 노출된 0부터 시작하는 위치
     */
    @Column(nullable = false, updatable = false)
    private int position;

    /**
     * 추천 노출 시점에 API가 사용한 검색 점수 정책 버전
     */
    @Column(name = "policy_version", nullable = false, updatable = false, length = 30)
    private String policyVersion;

    /** 추천 노출을 생성한 공통 또는 개인화 추천 유형 */
    @Enumerated(EnumType.STRING)
    @Column(name = "recommendation_type", nullable = false, updatable = false, length = 20)
    private FoodRecommendationType recommendationType;

    /**
     * 서버가 기록한 추천 노출 시각
     */
    @Column(name = "exposed_at", nullable = false, updatable = false)
    private Instant exposedAt;

    /**
     * 클라이언트가 추천 음식 선택 시 생성한 멱등 이벤트 식별자
     */
    @Column(name = "selection_event_id")
    private UUID selectionEventId;

    /**
     * 회원이 추천 음식을 선택한 서버 시각
     */
    @Column(name = "selected_at")
    private Instant selectedAt;

    protected FoodRecommendationExposureEvent() {
    }

    /**
     * 추천 음식 한 건의 노출 이벤트를 생성한다.
     *
     * @param exposureId 한 번의 추천 응답을 식별하는 노출 ID
     * @param memberId 추천 결과를 받은 회원 식별자
     * @param foodId 노출된 음식 식별자
     * @param position 추천 결과의 0부터 시작하는 노출 위치
     * @param policyVersion 추천에 적용된 검색 점수 정책 버전
     * @param exposedAt 서버가 기록한 추천 노출 시각
     * @return 선택 정보가 아직 연결되지 않은 신규 추천 노출 이벤트
     * @throws NullPointerException 노출 ID, 회원 ID 또는 노출 시각이 {@code null}인 경우
     * @throws IllegalArgumentException 음식 ID, 위치 또는 정책 버전이 유효하지 않은 경우
     */
    public static FoodRecommendationExposureEvent create(
            UUID exposureId,
            UUID memberId,
            long foodId,
            int position,
            String policyVersion,
            Instant exposedAt
    ) {
        return create(
                exposureId,
                memberId,
                foodId,
                position,
                policyVersion,
                FoodRecommendationType.PERSONALIZED,
                exposedAt
        );
    }

    /**
     * 추천 유형을 포함한 추천 음식 한 건의 노출 이벤트를 생성한다.
     *
     * @param exposureId 한 번의 추천 응답을 식별하는 노출 ID
     * @param memberId 추천 결과를 받은 회원 식별자
     * @param foodId 노출된 음식 식별자
     * @param position 추천 결과의 0부터 시작하는 노출 위치
     * @param policyVersion 추천에 적용된 검색 점수 정책 버전
     * @param recommendationType 공통 또는 개인화 추천 유형
     * @param exposedAt 서버가 기록한 추천 노출 시각
     * @return 선택 정보가 아직 연결되지 않은 신규 추천 노출 이벤트
     */
    public static FoodRecommendationExposureEvent create(
            UUID exposureId,
            UUID memberId,
            long foodId,
            int position,
            String policyVersion,
            FoodRecommendationType recommendationType,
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
        event.recommendationType = requireNonNull(
                recommendationType,
                "추천 유형이 필요합니다."
        );
        event.exposedAt = requireNonNull(exposedAt, "추천 노출 시각이 필요합니다.");
        return event;
    }

    /**
     * 노출된 추천 음식에 선택 이벤트를 연결한다.
     *
     * <p>같은 선택 이벤트 ID의 멱등 재적용은 허용하지만 이미 다른 선택 이벤트가
     * 연결된 노출 항목은 덮어쓰지 않는다.</p>
     *
     * @param eventId 클라이언트가 생성한 선택 이벤트 멱등 식별자
     * @param occurredAt 서버가 기록한 추천 음식 선택 시각
     * @throws NullPointerException 이벤트 ID 또는 선택 시각이 {@code null}인 경우
     * @throws IllegalStateException 다른 선택 이벤트가 이미 연결된 경우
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

    /**
     * Spring Data JPA에 현재 엔티티가 신규 저장 대상임을 알린다.
     *
     * @return 아직 영속화되지 않은 엔티티이면 {@code true}
     */
    @Override
    public boolean isNew() {
        return newEntity;
    }

    /**
     * 조회 또는 최초 저장이 완료된 엔티티를 기존 상태로 변경한다.
     */
    @PostLoad
    @PostPersist
    private void markNotNew() {
        newEntity = false;
    }
}
