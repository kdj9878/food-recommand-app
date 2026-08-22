package com.recommendfood.backend.member.internal.records;

import java.time.Instant;

/**
 * 설정 화면에 제공하는 이력 활용 동의 상태
 *
 * @param consented 현재 정책에 대한 유효한 동의 여부
 * @param policyVersion 마지막으로 동의한 정책 버전
 * @param currentPolicyVersion 현재 서버가 요구하는 정책 버전
 * @param agreedAt 마지막 동의 시각
 * @param withdrawnAt 마지막 철회 시각
 * @param updatedAt 마지막 상태 변경 시각
 */
public record HistoryUsageConsentResponse(
        boolean consented,
        String policyVersion,
        String currentPolicyVersion,
        Instant agreedAt,
        Instant withdrawnAt,
        Instant updatedAt
) {
}
