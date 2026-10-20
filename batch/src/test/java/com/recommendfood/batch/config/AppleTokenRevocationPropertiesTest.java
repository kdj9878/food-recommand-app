package com.recommendfood.batch.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AppleTokenRevocationPropertiesTest {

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

    static AppleTokenRevocationProperties properties(boolean enabled, int maxAttempts) {
        return new AppleTokenRevocationProperties(
                enabled,
                "0 * * * * *",
                20,
                maxAttempts,
                Duration.ofMinutes(1),
                Duration.ofMinutes(6),
                "xyz.meochuri.app",
                "team-id",
                "key-id",
                "private-key",
                "v1=" + java.util.Base64.getEncoder().encodeToString(new byte[32])
        );
    }
}
