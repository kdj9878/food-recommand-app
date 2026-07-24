package com.recommendfood.backend.searchhistory.internal.application;

import java.time.Instant;
import java.util.UUID;

/**
 * 확정 검색 저장 결과이다.
 *
 * @param searchSessionId 신규 또는 기존 검색 세션 식별자
 * @param duplicate 제한 시간 안에 동일 검색이 존재했는지 여부
 * @param searchedAt 신규 검색 시각 또는 기존 세션의 최초 검색 시각
 */
public record FoodSearchRecordResult(
        UUID searchSessionId,
        boolean duplicate,
        Instant searchedAt
) {
}
