package com.recommendfood.backend.searchhistory.internal.records;

import java.time.Instant;
import java.util.UUID;

/**
 * 확정 음식 검색 저장 응답이다.
 *
 * @param searchSessionId 신규 또는 기존 검색 세션 식별자
 * @param duplicate 제한 시간 안에 동일 검색이 존재했는지 여부
 * @param searchedAt 신규 검색 시각 또는 기존 세션의 최초 검색 시각
 * @param recorded 이력 저장 여부
 */
public record FoodSearchRecordResponse(
        UUID searchSessionId,
        boolean duplicate,
        Instant searchedAt,
        boolean recorded
) {
}
