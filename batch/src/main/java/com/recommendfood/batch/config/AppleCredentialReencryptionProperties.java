package com.recommendfood.batch.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import com.recommendfood.common.security.AppleCredentialCipher;

/**
 * Apple credential 암호화 키 교체 Job 설정.
 *
 * @param enabled 스케줄 실행 여부
 * @param cron 배치 실행 cron
 * @param batchSize 실행 한 번에 처리할 최대 credential 수
 * @param activeKeyVersion 새 암호문에 사용할 활성 키 버전
 * @param encryptionKeys 복호화와 재암호화에 사용할 키 링
 */
@ConfigurationProperties(prefix = "member.apple-credential-reencryption")
public record AppleCredentialReencryptionProperties(
        boolean enabled,
        String cron,
        int batchSize,
        String activeKeyVersion,
        String encryptionKeys
) {

    /**
     * 재암호화 실행 설정과 활성 키를 검증한다.
     *
     * @throws IllegalArgumentException cron 또는 처리 개수가 유효하지 않은 경우
     * @throws IllegalStateException 활성화된 Job의 암호화 키 설정이 유효하지 않은 경우
     */
    public AppleCredentialReencryptionProperties {
        if (cron == null || cron.isBlank()) {
            throw new IllegalArgumentException("Apple credential 재암호화 cron이 필요합니다.");
        }
        if (batchSize < 1) {
            throw new IllegalArgumentException("Apple credential 재암호화 처리 개수는 1 이상이어야 합니다.");
        }
        cron = cron.strip();
        if (enabled) {
            new AppleCredentialCipher(activeKeyVersion, encryptionKeys)
                    .validateEncryptionConfiguration();
        }
    }
}
