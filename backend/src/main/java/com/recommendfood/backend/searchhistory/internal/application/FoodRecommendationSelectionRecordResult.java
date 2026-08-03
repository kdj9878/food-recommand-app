package com.recommendfood.backend.searchhistory.internal.application;

import java.time.Instant;
import java.util.UUID;

/**
 * 추천 음식 선택 이벤트 저장 결과다.
 *
 * @param eventId 클라이언트 멱등 이벤트 식별자
 * @param duplicate 기존 이벤트를 반환했는지 여부
 * @param occurredAt 서버가 기록한 선택 시각
 * @param recorded 실제 저장 또는 기존 이벤트 반환 여부
 */
public record FoodRecommendationSelectionRecordResult(
        UUID eventId,
        boolean duplicate,
        Instant occurredAt,
        boolean recorded
) {
    /** 저장된 추천 선택 결과를 생성한다. */
    public FoodRecommendationSelectionRecordResult(
            UUID eventId,
            boolean duplicate,
            Instant occurredAt
    ) {
        this(eventId, duplicate, occurredAt, true);
    }

    /**
     * 이력 활용 미동의로 저장하지 않은 추천 선택 결과를 생성한다.
     *
     * @param eventId 클라이언트가 생성한 멱등 이벤트 ID
     * @return 저장 시각이 없는 미저장 결과
     */
    public static FoodRecommendationSelectionRecordResult notRecorded(UUID eventId) {
        return new FoodRecommendationSelectionRecordResult(eventId, false, null, false);
    }
}
