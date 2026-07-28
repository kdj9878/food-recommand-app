package com.recommendfood.backend.searchhistory.internal.application;

import java.time.Instant;
import java.util.UUID;

/**
 * 추천 음식 선택 이벤트 저장 결과다.
 *
 * @param eventId 클라이언트 멱등 이벤트 식별자
 * @param duplicate 기존 이벤트를 반환했는지 여부
 * @param occurredAt 서버가 기록한 선택 시각
 */
public record FoodRecommendationSelectionRecordResult(
        UUID eventId,
        boolean duplicate,
        Instant occurredAt
) {
}
