package com.recommendfood.common.domain.searchhistory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FoodRecommendationExposureEventTest {

    private static final UUID EXPOSURE_ID = UUID.randomUUID();
    private static final UUID MEMBER_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-07-28T12:00:00Z");

    @DisplayName("추천 노출 이벤트를 생성하고 선택을 연결한다")
    @Test
    void createsAndSelectsExposure() {
        FoodRecommendationExposureEvent event = event();
        UUID selectionEventId = UUID.randomUUID();

        event.select(selectionEventId, NOW.plusSeconds(10));

        assertThat(event.getExposureId()).isEqualTo(EXPOSURE_ID);
        assertThat(event.getMemberId()).isEqualTo(MEMBER_ID);
        assertThat(event.getRecommendationType())
                .isEqualTo(FoodRecommendationType.PERSONALIZED);
        assertThat(event.getSelectionEventId()).isEqualTo(selectionEventId);
        assertThat(event.getSelectedAt()).isEqualTo(NOW.plusSeconds(10));
        assertThat(event.isNew()).isTrue();
    }

    @DisplayName("다른 선택 이벤트로 이미 선택된 추천을 덮어쓸 수 없다")
    @Test
    void rejectsDifferentSelectionEvent() {
        FoodRecommendationExposureEvent event = event();
        event.select(UUID.randomUUID(), NOW);

        assertThatThrownBy(() -> event.select(UUID.randomUUID(), NOW))
                .isInstanceOf(IllegalStateException.class);
    }

    @DisplayName("잘못된 음식 ID와 노출 위치를 거부한다")
    @Test
    void rejectsInvalidExposureValues() {
        assertThatThrownBy(() -> FoodRecommendationExposureEvent.create(
                EXPOSURE_ID,
                MEMBER_ID,
                0,
                0,
                "v2",
                NOW
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> FoodRecommendationExposureEvent.create(
                EXPOSURE_ID,
                MEMBER_ID,
                1,
                -1,
                "v2",
                NOW
        )).isInstanceOf(IllegalArgumentException.class);
    }

    private FoodRecommendationExposureEvent event() {
        return FoodRecommendationExposureEvent.create(
                EXPOSURE_ID,
                MEMBER_ID,
                10L,
                0,
                " v2 ",
                NOW
        );
    }
}
