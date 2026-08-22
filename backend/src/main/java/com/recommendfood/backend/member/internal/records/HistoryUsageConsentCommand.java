package com.recommendfood.backend.member.internal.records;

/**
 * 이력 활용 동의 상태 변경 명령
 *
 * @param consented 변경할 동의 여부
 * @param policyVersion 동의할 정책 버전. 철회할 때는 생략 가능
 */
public record HistoryUsageConsentCommand(boolean consented, String policyVersion) {
}
