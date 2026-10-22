package com.recommendfood.batch.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

import com.recommendfood.common.security.AppleCredentialCipher;

/**
 * Apple refresh token 철회 Job 설정.
 *
 * @param enabled 예약 실행 여부
 * @param cron 예약 실행 cron
 * @param batchSize 한 번에 조회할 최대 작업 수
 * @param maxAttempts 작업별 최대 시도 횟수
 * @param initialBackoff 최초 재시도 대기 시간
 * @param maxBackoff 재시도 대기 시간 상한
 * @param clientId Apple App ID
 * @param teamId Apple Developer Team ID
 * @param keyId Sign in with Apple private key ID
 * @param privateKey Sign in with Apple PKCS#8 private key
 * @param encryptionKeys credential 복호화 키 링
 */
@ConfigurationProperties(prefix = "member.apple-token-revocation")
public record AppleTokenRevocationProperties(
        boolean enabled,
        String cron,
        int batchSize,
        int maxAttempts,
        Duration initialBackoff,
        Duration maxBackoff,
        String clientId,
        String teamId,
        String keyId,
        String privateKey,
        String encryptionKeys
) {
    /** 설정값을 검증하고 cron을 정규화한다. */
    public AppleTokenRevocationProperties {
        if (cron == null || cron.isBlank()) {
            throw new IllegalArgumentException("Apple token 철회 cron이 필요합니다.");
        }
        if (batchSize < 1 || maxAttempts < 1 || initialBackoff == null
                || initialBackoff.isNegative() || initialBackoff.isZero()
                || maxBackoff == null || maxBackoff.compareTo(initialBackoff) < 0) {
            throw new IllegalArgumentException("Apple token 철회 재시도 설정이 올바르지 않습니다.");
        }
        cron = cron.strip();
        if (enabled) {
            requireSetting(clientId, "APPLE_CLIENT_ID");
            requireSetting(teamId, "APPLE_TEAM_ID");
            requireSetting(keyId, "APPLE_KEY_ID");
            requireSetting(privateKey, "APPLE_PRIVATE_KEY");
            requireSetting(encryptionKeys, "APPLE_CREDENTIAL_ENCRYPTION_KEYS");
            new AppleCredentialCipher("", encryptionKeys).validateDecryptionConfiguration();
        }
    }

    private static void requireSetting(String value, String environmentVariable) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    "Apple token 철회 활성화에는 " + environmentVariable + " 설정이 필요합니다."
            );
        }
    }

    /**
     * 완료된 실패 횟수에 해당하는 지수 backoff를 계산한다.
     *
     * @param completedAttemptCount 이번 실패를 포함한 완료 시도 횟수
     * @return 설정된 상한 이내의 다음 대기 시간
     */
    public Duration retryDelay(int completedAttemptCount) {
        Duration delay = initialBackoff;
        for (int count = 1;
                count < completedAttemptCount && delay.compareTo(maxBackoff) < 0;
                count++) {
            delay = delay.multipliedBy(2);
            if (delay.compareTo(maxBackoff) > 0) {
                return maxBackoff;
            }
        }
        return delay;
    }
}
