package com.recommendfood.common.domain.searchhistory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FoodSelectionEventTest {

    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID EVENT_ID =
            UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID SESSION_ID =
            UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final Instant OCCURRED_AT = Instant.parse("2026-07-27T12:00:00Z");

    @DisplayName("음식 선택 이벤트를 서버 식별자와 필수 payload로 생성한다")
    @Test
    void createsFoodSelectionEvent() {
        FoodSelectionEvent event = createEvent();

        assertThat(event.getId()).isNotNull();
        assertThat(event.getMemberId()).isEqualTo(MEMBER_ID);
        assertThat(event.getEventId()).isEqualTo(EVENT_ID);
        assertThat(event.getSearchSessionId()).isEqualTo(SESSION_ID);
        assertThat(event.getFoodId()).isEqualTo(10L);
        assertThat(event.getPosition()).isZero();
        assertThat(event.getOccurredAt()).isEqualTo(OCCURRED_AT);
        assertThat(event.isNew()).isTrue();
    }

    @DisplayName("검색 세션, 음식과 위치가 모두 같을 때만 같은 멱등 payload이다")
    @Test
    void comparesIdempotentPayload() {
        FoodSelectionEvent event = createEvent();

        assertThat(event.hasSamePayload(SESSION_ID, 10L, 0)).isTrue();
        assertThat(event.hasSamePayload(UUID.randomUUID(), 10L, 0)).isFalse();
        assertThat(event.hasSamePayload(SESSION_ID, 11L, 0)).isFalse();
        assertThat(event.hasSamePayload(SESSION_ID, 10L, 1)).isFalse();
    }

    @DisplayName("유효하지 않은 음식 ID와 노출 위치를 거부한다")
    @Test
    void rejectsInvalidNumericValues() {
        assertThatThrownBy(() -> createEvent(0L, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("음식 ID는 1 이상이어야 합니다.");
        assertThatThrownBy(() -> createEvent(10L, -1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("검색 결과 위치는 0 이상이어야 합니다.");
    }

    @DisplayName("필수 식별자와 발생 시각이 없으면 이벤트를 생성할 수 없다")
    @Test
    void rejectsNullRequiredValues() {
        assertThatThrownBy(() -> FoodSelectionEvent.create(
                null, EVENT_ID, SESSION_ID, 10L, 0, OCCURRED_AT))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("회원 ID가 필요합니다.");
        assertThatThrownBy(() -> FoodSelectionEvent.create(
                MEMBER_ID, null, SESSION_ID, 10L, 0, OCCURRED_AT))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("이벤트 ID가 필요합니다.");
        assertThatThrownBy(() -> FoodSelectionEvent.create(
                MEMBER_ID, EVENT_ID, null, 10L, 0, OCCURRED_AT))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("검색 세션 ID가 필요합니다.");
        assertThatThrownBy(() -> FoodSelectionEvent.create(
                MEMBER_ID, EVENT_ID, SESSION_ID, 10L, 0, null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("이벤트 발생 시각이 필요합니다.");
    }

    private FoodSelectionEvent createEvent() {
        return createEvent(10L, 0);
    }

    private FoodSelectionEvent createEvent(long foodId, int position) {
        return FoodSelectionEvent.create(
                MEMBER_ID,
                EVENT_ID,
                SESSION_ID,
                foodId,
                position,
                OCCURRED_AT
        );
    }
}
