package com.recommendfood.batch.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AppleCredentialReencryptionPropertiesTest {
    private static final String V1_KEY = Base64.getEncoder().encodeToString(new byte[32]);

    @DisplayName("재암호화가 활성화되면 활성 키와 키 링을 검증한다")
    @Test
    void validatesEnabledEncryptionConfiguration() {
        var properties = properties(true, "v1", "v1=" + V1_KEY);

        assertThat(properties.enabled()).isTrue();
        assertThat(properties.cron()).isEqualTo("0 */5 * * * *");
        assertThat(properties.batchSize()).isEqualTo(100);

        assertThatThrownBy(() -> properties(true, "v2", "v1=" + V1_KEY))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Apple credential 암호화 키를 찾을 수 없습니다.");
    }

    @DisplayName("재암호화가 비활성화되면 키 설정 없이 기동할 수 있다")
    @Test
    void allowsMissingKeysWhenDisabled() {
        assertThat(properties(false, "", "")).isNotNull();
    }

    @DisplayName("cron과 실행당 처리 개수 경계를 검증한다")
    @Test
    void rejectsInvalidSchedulingConfiguration() {
        assertThatThrownBy(() -> new AppleCredentialReencryptionProperties(
                false, " ", 100, "", ""
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AppleCredentialReencryptionProperties(
                false, "0 */5 * * * *", 0, "", ""
        )).isInstanceOf(IllegalArgumentException.class);
    }

    static AppleCredentialReencryptionProperties properties(
            boolean enabled,
            String activeKeyVersion,
            String keys
    ) {
        return new AppleCredentialReencryptionProperties(
                enabled,
                " 0 */5 * * * * ",
                100,
                activeKeyVersion,
                keys
        );
    }
}
