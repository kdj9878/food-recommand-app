package com.recommendfood.batch.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Base64;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class AppleTokenRevocationPropertiesTest {
    private static final String VALID_KEYS =
            "v1=" + Base64.getEncoder().encodeToString(new byte[32]);

    @DisplayName("철회 재시도 간격은 지수 증가하고 설정된 상한을 넘지 않는다")
    @Test
    void calculatesCappedExponentialBackoff() {
        var properties = properties(true, 10);

        assertThat(properties.retryDelay(1)).isEqualTo(Duration.ofMinutes(1));
        assertThat(properties.retryDelay(3)).isEqualTo(Duration.ofMinutes(4));
        assertThat(properties.retryDelay(4)).isEqualTo(Duration.ofMinutes(6));
    }

    @DisplayName("최대 시도 횟수가 0이면 설정을 거부한다")
    @Test
    void rejectsInvalidRetryPolicy() {
        assertThatThrownBy(() -> properties(true, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Apple token 철회 재시도 설정이 올바르지 않습니다.");
    }

    @DisplayName("철회 기능이 활성화되면 모든 Apple 연동 설정이 필요하다")
    @ParameterizedTest(name = "누락 설정: {0}")
    @MethodSource("missingRequiredSettings")
    void rejectsMissingRequiredSetting(
            String environmentVariable,
            String clientId,
            String teamId,
            String keyId,
            String privateKey,
            String encryptionKeys
    ) {
        assertThatThrownBy(() -> properties(
                true, 10, clientId, teamId, keyId, privateKey, encryptionKeys
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(environmentVariable);
    }

    @DisplayName("철회 기능이 비활성화되면 Apple 연동 설정 없이 기동할 수 있다")
    @Test
    void allowsMissingAppleSettingsWhenDisabled() {
        assertThat(properties(false, 10, "", "", "", "", "")).isNotNull();
    }

    @DisplayName("철회 기능이 활성화되면 키 링 전체의 AES-256 형식을 검증한다")
    @Test
    void rejectsMalformedEncryptionKeyRing() {
        assertThatThrownBy(() -> properties(
                true,
                10,
                "client",
                "team",
                "key",
                "private",
                VALID_KEYS + ",v2=not-base64!"
        ))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Apple credential 암호화 키 형식이 올바르지 않습니다.");
    }

    static AppleTokenRevocationProperties properties(boolean enabled, int maxAttempts) {
        return properties(
                enabled,
                maxAttempts,
                "xyz.meochuri.app",
                "team-id",
                "key-id",
                "private-key",
                VALID_KEYS
        );
    }

    private static AppleTokenRevocationProperties properties(
            boolean enabled,
            int maxAttempts,
            String clientId,
            String teamId,
            String keyId,
            String privateKey,
            String encryptionKeys
    ) {
        return new AppleTokenRevocationProperties(
                enabled,
                "0 * * * * *",
                20,
                maxAttempts,
                Duration.ofMinutes(1),
                Duration.ofMinutes(6),
                clientId,
                teamId,
                keyId,
                privateKey,
                encryptionKeys
        );
    }

    private static Stream<Arguments> missingRequiredSettings() {
        return Stream.of(
                Arguments.of("APPLE_CLIENT_ID", " ", "team", "key", "private", VALID_KEYS),
                Arguments.of("APPLE_TEAM_ID", "client", null, "key", "private", VALID_KEYS),
                Arguments.of("APPLE_KEY_ID", "client", "team", "", "private", VALID_KEYS),
                Arguments.of("APPLE_PRIVATE_KEY", "client", "team", "key", " ", VALID_KEYS),
                Arguments.of(
                        "APPLE_CREDENTIAL_ENCRYPTION_KEYS",
                        "client", "team", "key", "private", null
                )
        );
    }
}
