package com.recommendfood.backend.searchhistory.internal.application;

import java.time.Instant;
import java.util.UUID;

/**
 * 확정 검색 저장 결과이다.
 *
 * @param searchSessionId 신규 또는 기존 검색 세션 식별자
 * @param duplicate 제한 시간 안에 동일 검색이 존재했는지 여부
 * @param searchedAt 신규 검색 시각 또는 기존 세션의 최초 검색 시각
 * @param recorded 실제 저장 또는 기존 세션 반환 여부
 */
public record FoodSearchRecordResult(
        UUID searchSessionId,
        boolean duplicate,
        Instant searchedAt,
        boolean recorded
) {
    /**
     * 저장된 검색 세션 결과를 생성한다.
     */
    public FoodSearchRecordResult(UUID searchSessionId, boolean duplicate, Instant searchedAt) {
        this(searchSessionId, duplicate, searchedAt, true);
    }

    /**
     * 이력 활용 미동의로 저장하지 않은 결과를 생성한다.
     *
     * @return 세션 식별자와 저장 시각이 없는 미저장 결과
     */
    public static FoodSearchRecordResult notRecorded() {
        return new FoodSearchRecordResult(null, false, null, false);
    }
}
