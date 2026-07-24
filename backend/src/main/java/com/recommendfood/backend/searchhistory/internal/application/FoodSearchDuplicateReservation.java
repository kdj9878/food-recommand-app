package com.recommendfood.backend.searchhistory.internal.application;

import java.time.Instant;
import java.util.UUID;

/**
 * Redis 중복 키 예약 결과이다.
 *
 * @param sessionId 예약된 검색 세션 ID
 * @param searchedAt 최초 예약 검색 시각
 * @param token 예약 소유권 확인에 사용하는 캐시 원문
 * @param owner 현재 요청이 새 예약을 획득했는지 여부
 */
public record FoodSearchDuplicateReservation(
        UUID sessionId,
        Instant searchedAt,
        String token,
        boolean owner
) {
}
