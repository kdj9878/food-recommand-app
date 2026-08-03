package com.recommendfood.batch.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 배치가 유효한 이력 활용 동의를 판정할 때 사용하는 개인정보 정책 설정
 *
 * @param policyVersion 현재 유효한 이력 활용 동의 정책 버전
 */
@ConfigurationProperties(prefix = "food-search.history-usage-consent")
public record HistoryUsageConsentBatchProperties(String policyVersion) {

    /** 현재 동의 정책 버전의 형식을 검증한다. */
    public HistoryUsageConsentBatchProperties {
        if (policyVersion == null || policyVersion.isBlank()) {
            throw new IllegalArgumentException("이력 활용 동의 정책 버전은 필수입니다.");
        }
        policyVersion = policyVersion.strip();
    }
}
