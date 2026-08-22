package com.recommendfood.backend.member;

import java.time.Instant;

/**
 * 회원의 현재 검색·행동 이력 활용 동의 상태
 *
 * @param consented 현재 동의 여부
 * @param policyVersion 마지막으로 동의한 정책 버전
 * @param currentPolicyVersion 현재 서버가 요구하는 정책 버전
 * @param agreedAt 마지막 동의 시각
 * @param withdrawnAt 마지막 철회 시각
 * @param updatedAt 동의 상태 마지막 변경 시각
 */
public record HistoryUsageConsentStatus(
        boolean consented,
        String policyVersion,
        String currentPolicyVersion,
        Instant agreedAt,
        Instant withdrawnAt,
        Instant updatedAt
) {

    /**
     * 저장된 동의 정보가 없는 회원의 기본 미동의 상태를 생성한다.
     *
     * @return 시각과 정책 버전이 없는 미동의 상태
     */
    public static HistoryUsageConsentStatus notConsented(String currentPolicyVersion) {
        return new HistoryUsageConsentStatus(
                false,
                null,
                currentPolicyVersion,
                null,
                null,
                null
        );
    }
}
