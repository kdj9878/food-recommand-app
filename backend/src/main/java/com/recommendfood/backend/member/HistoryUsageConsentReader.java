package com.recommendfood.backend.member;

import java.util.UUID;

/**
 * 회원의 검색·행동 이력 활용 동의 상태를 제공하는 회원 모듈 공개 계약
 */
public interface HistoryUsageConsentReader {

    /**
     * 이력 저장 트랜잭션이 끝날 때까지 회원을 잠그고 최신 정책 동의를 확인한다.
     *
     * <p>철회와 같은 회원 행 잠금으로 동의 확인 이후의 저장과 철회 후 삭제를 직렬화한다.
     * 호출자는 반환 이후의 이력 저장까지 동일한 쓰기 트랜잭션에서 수행해야 한다.</p>
     *
     * @param memberId 이력을 기록할 회원 ID
     * @return 활성 회원이 현재 정책에 동의했으면 {@code true}, 회원 또는 동의가 없으면 {@code false}
     * @throws IllegalArgumentException 회원 ID가 {@code null}인 경우
     * @throws org.springframework.transaction.IllegalTransactionStateException 활성 트랜잭션이 없는 경우
     */
    boolean hasConsentForUpdate(UUID memberId);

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
