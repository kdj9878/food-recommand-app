package com.recommendfood.backend.member.internal.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 검색·행동 이력 활용 동의 정책 설정
 *
 * @param policyVersion 현재 동의를 받을 정책 버전
 */
@ConfigurationProperties(prefix = "app.privacy.history-usage-consent")
public record HistoryUsageConsentProperties(String policyVersion) {

    /**
     * 정책 버전 설정을 검증한다.
     */
    public HistoryUsageConsentProperties {
        if (policyVersion == null || policyVersion.isBlank()) {
            throw new IllegalArgumentException("이력 활용 동의 정책 버전은 필수입니다.");
        }
        policyVersion = policyVersion.trim();
        if (policyVersion.length() > 50) {
            throw new IllegalArgumentException("이력 활용 동의 정책 버전은 50자 이하여야 합니다.");
        }
    }
}
