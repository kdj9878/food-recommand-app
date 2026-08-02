package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class HistoryUsageConsentPropertiesTest {

    @DisplayName("정책 버전의 앞뒤 공백을 제거한다")
    @Test
    void constructorTrimsPolicyVersion() {
        HistoryUsageConsentProperties properties =
                new HistoryUsageConsentProperties(" privacy-v1 ");

        assertThat(properties.policyVersion()).isEqualTo("privacy-v1");
    }

    @DisplayName("비어 있거나 너무 긴 정책 버전을 거부한다")
    @Test
    void constructorRejectsInvalidPolicyVersion() {
        assertThatThrownBy(() -> new HistoryUsageConsentProperties(" "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("이력 활용 동의 정책 버전은 필수입니다.");
        assertThatThrownBy(() -> new HistoryUsageConsentProperties("v".repeat(51)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("이력 활용 동의 정책 버전은 50자 이하여야 합니다.");
    }
}
