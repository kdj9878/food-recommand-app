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
 * 회원이 확정 검색 결과에서 음식을 선택한 원본 이벤트이다.
 *
 * <p>클라이언트가 생성한 {@code eventId}는 회원별 멱등 키로 사용한다. 발생 시각은
 * 클라이언트 값이 아니라 서버 시각으로 기록한다.</p>
 */
@Entity
@Table(
        name = "food_selection_events",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_food_selection_event_member_event",
                columnNames = {"member_id", "event_id"}
        ),
        indexes = {
                @Index(
                        name = "idx_food_selection_event_retention",
                        columnList = "occurred_at, id"
                ),
                @Index(
                        name = "idx_food_selection_event_member_food_occurred",
                        columnList = "member_id, food_id, occurred_at, id"
                ),
                @Index(
                        name = "idx_food_selection_event_member_occurred",
                        columnList = "member_id, occurred_at, id"
                ),
                @Index(
                        name = "idx_food_selection_event_session_member",
                        columnList = "search_session_id, member_id"
                )
        }
)
@Getter
public class FoodSelectionEvent implements Persistable<UUID> {

    /**
     * 서버가 생성한 원본 이벤트 식별자이다.
     */
    @Id
    private UUID id;

    /**
     * 애플리케이션 할당 ID를 가진 엔티티의 신규 여부이다.
     */
    @Transient
    private boolean newEntity = true;

    /**
     * 선택한 회원 식별자이다.
     */
    @Column(name = "member_id", nullable = false, updatable = false)
    private UUID memberId;

    /**
     * 클라이언트가 네트워크 재시도 멱등성을 위해 생성한 식별자이다.
     */
    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    /**
     * 선택이 발생한 확정 검색 세션 식별자이다.
     */
    @Column(name = "search_session_id", nullable = false, updatable = false)
    private UUID searchSessionId;

    /**
     * 회원이 선택한 음식 식별자이다.
     */
    @Column(name = "food_id", nullable = false, updatable = false)
    private long foodId;

    /**
     * 검색 결과에서 음식이 노출된 0부터 시작하는 위치이다.
     */
    @Column(nullable = false, updatable = false)
    private int position;

    /**
     * 서버가 기록한 이벤트 발생 시각이다.
     */
    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    /**
     * JPA에서 사용할 기본 생성자이다.
     */
    protected FoodSelectionEvent() {
    }

    /**
     * 확정 검색 결과의 음식 선택 이벤트를 생성한다.
     *
     * @param memberId 선택한 회원 식별자
     * @param eventId 클라이언트가 생성한 멱등 이벤트 식별자
     * @param searchSessionId 선택이 발생한 검색 세션 식별자
     * @param foodId 선택한 음식 식별자
     * @param position 검색 결과의 0부터 시작하는 노출 위치
     * @param occurredAt 서버가 기록한 발생 시각
     * @return 신규 음식 선택 이벤트
     * @throws NullPointerException 필수 식별자 또는 발생 시각이 {@code null}인 경우
     * @throws IllegalArgumentException 음식 ID가 1보다 작거나 위치가 음수인 경우
     */
    public static FoodSelectionEvent create(
            UUID memberId,
            UUID eventId,
            UUID searchSessionId,
            long foodId,
            int position,
            Instant occurredAt
    ) {
        if (foodId < 1) {
            throw new IllegalArgumentException("음식 ID는 1 이상이어야 합니다.");
        }
        if (position < 0) {
            throw new IllegalArgumentException("검색 결과 위치는 0 이상이어야 합니다.");
        }

        FoodSelectionEvent event = new FoodSelectionEvent();
        event.id = UUID.randomUUID();
        event.memberId = requireNonNull(memberId, "회원 ID가 필요합니다.");
        event.eventId = requireNonNull(eventId, "이벤트 ID가 필요합니다.");
        event.searchSessionId = requireNonNull(searchSessionId, "검색 세션 ID가 필요합니다.");
        event.foodId = foodId;
        event.position = position;
        event.occurredAt = requireNonNull(occurredAt, "이벤트 발생 시각이 필요합니다.");
        return event;
    }

    /**
     * 요청이 저장된 이벤트와 같은 멱등 payload인지 확인한다.
     *
     * @param searchSessionId 요청의 검색 세션 식별자
     * @param foodId 요청의 음식 식별자
     * @param position 요청의 검색 결과 위치
     * @return 저장된 이벤트와 모든 payload가 같으면 {@code true}
     */
    public boolean hasSamePayload(UUID searchSessionId, long foodId, int position) {
        return this.searchSessionId.equals(searchSessionId)
                && this.foodId == foodId
                && this.position == position;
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
