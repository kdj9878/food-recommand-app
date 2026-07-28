package com.recommendfood.backend.searchhistory.internal.application;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * 동일 회원의 동일 검색 조건을 제한 시간 동안 한 번만 예약하는 캐시이다.
 */
public interface FoodSearchDuplicateCache {

    /**
     * 검색 조건을 원자적으로 예약하거나 이미 예약된 검색 세션을 반환한다.
     *
     * @param memberId 검색을 확정한 회원 식별자
     * @param conditionFingerprint 정규화된 검색 조건의 SHA-256 지문
     * @param candidateSessionId 신규 예약에 사용할 검색 세션 식별자
     * @param searchedAt 서버가 기록한 검색 확정 시각
     * @param ttl 중복 예약을 유지할 시간
     * @return 신규 예약 소유권 또는 기존 검색 세션 정보를 포함한 예약 결과
     */
    FoodSearchDuplicateReservation reserve(
            UUID memberId,
            String conditionFingerprint,
            UUID candidateSessionId,
            Instant searchedAt,
            Duration ttl
    );

    /**
     * DB 트랜잭션이 커밋된 예약을 확정 상태로 변경한다.
     *
     * @param memberId 검색을 확정한 회원 식별자
     * @param conditionFingerprint 정규화된 검색 조건의 SHA-256 지문
     * @param reservation 확정할 예약과 소유권 토큰
     * @param ttl 확정된 중복 키를 유지할 시간
     */
    void commit(
            UUID memberId,
            String conditionFingerprint,
            FoodSearchDuplicateReservation reservation,
            Duration ttl
    );

    /**
     * DB 저장에 실패한 예약을 소유권 확인 후 제거한다.
     *
     * @param memberId 검색을 확정한 회원 식별자
     * @param conditionFingerprint 정규화된 검색 조건의 SHA-256 지문
     * @param reservation 제거할 예약과 소유권 토큰
     */
    void release(
            UUID memberId,
            String conditionFingerprint,
            FoodSearchDuplicateReservation reservation
    );

    /**
     * 회원의 모든 검색 중복 예약을 제거한다.
     *
     * @param memberId 탈퇴한 회원 식별자
     */
    default void evictMember(UUID memberId) {
    }
}
