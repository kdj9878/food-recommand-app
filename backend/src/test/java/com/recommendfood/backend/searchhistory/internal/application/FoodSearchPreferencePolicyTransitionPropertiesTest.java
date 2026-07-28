package com.recommendfood.backend.searchhistory.internal.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FoodSearchPreferencePolicyTransitionPropertiesTest {

    @DisplayName("유효한 정책 버전 전환 검증 기준을 허용한다")
    @Test
    void acceptsValidTransitionCriteria() {
        new FoodSearchPreferencePolicyTransitionProperties(
                true,
                100,
                Duration.ofDays(2)
        );
    }

    @DisplayName("최소 집계 회원 수가 0 이하면 거부한다")
    @Test
    void rejectsNonPositiveMinimumMemberCount() {
        assertThatThrownBy(() -> new FoodSearchPreferencePolicyTransitionProperties(
                true,
                0,
                Duration.ofDays(2)
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("최소 집계 회원 수");
    }

    @DisplayName("최대 집계 경과 시간이 0 이하면 거부한다")
    @Test
    void rejectsNonPositiveMaximumAggregateAge() {
        assertThatThrownBy(() -> new FoodSearchPreferencePolicyTransitionProperties(
                true,
                1,
                Duration.ZERO
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("집계 최대 경과 시간");
    }
}
