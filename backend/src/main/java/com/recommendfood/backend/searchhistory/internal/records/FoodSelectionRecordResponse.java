package com.recommendfood.backend.searchhistory.internal.records;

import java.time.Instant;
import java.util.UUID;

/**
 * 음식 선택 이벤트 저장 응답이다.
 *
 * @param eventId 클라이언트 이벤트 식별자
 * @param duplicate 동일 이벤트 재요청 여부
 * @param occurredAt 서버가 최초로 기록한 발생 시각
 * @param recorded 이력 저장 여부
 */
public record FoodSelectionRecordResponse(
        UUID eventId,
        boolean duplicate,
        Instant occurredAt,
        boolean recorded
) {
}
