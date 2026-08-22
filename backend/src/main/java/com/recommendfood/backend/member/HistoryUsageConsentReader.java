package com.recommendfood.backend.member;

import java.util.UUID;

/**
 * 회원의 검색·행동 이력 활용 동의 상태를 제공하는 회원 모듈 공개 계약
 */
public interface HistoryUsageConsentReader {

    /**
     * 회원의 현재 이력 활용 동의 상태를 조회한다.
     *
     * <p>동의 정보가 없는 회원은 미동의 상태를 반환한다.</p>
     *
     * @param memberId 조회할 회원 ID
     * @return 현재 이력 활용 동의 상태
     */
    HistoryUsageConsentStatus getConsentStatus(UUID memberId);

    /**
     * 회원이 현재 이력 활용에 동의했는지 확인한다.
     *
     * @param memberId 조회할 회원 ID
     * @return 동의 상태이면 {@code true}
     */
    default boolean hasConsent(UUID memberId) {
        return getConsentStatus(memberId).consented();
    }
}
