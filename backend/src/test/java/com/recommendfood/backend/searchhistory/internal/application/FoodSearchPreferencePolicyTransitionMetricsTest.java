package com.recommendfood.backend.searchhistory.internal.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class FoodSearchPreferencePolicyTransitionMetricsTest {

    @DisplayName("정책 전환 결과와 집계 상태를 민감정보 없이 기록한다")
    @Test
    void recordsValidationResultsAndSnapshot() {
        var registry = new SimpleMeterRegistry();
        var metrics = new FoodSearchPreferencePolicyTransitionMetrics(registry);
        Instant now = Instant.parse("2026-07-28T12:00:00Z");

        metrics.recordSkipped();
        metrics.recordInsufficientMembers(2);
        metrics.recordMissingLatestAggregate(3);
        metrics.recordStale(4, now.minusSeconds(20), now);
        metrics.recordSuccess(5, now.plusSeconds(1), now);

        assertThat(counter(registry, "skipped")).isEqualTo(1);
        assertThat(counter(registry, "insufficient_members")).isEqualTo(1);
        assertThat(counter(registry, "missing_latest")).isEqualTo(1);
        assertThat(counter(registry, "stale")).isEqualTo(1);
        assertThat(counter(registry, "success")).isEqualTo(1);
        assertThat(registry
                .get("recommend.food.search.preference.policy.members")
                .gauge()
                .value()).isEqualTo(5);
        assertThat(registry
                .get("recommend.food.search.preference.policy.aggregate.age")
                .gauge()
                .value()).isZero();
    }

    private double counter(SimpleMeterRegistry registry, String result) {
        return registry
                .get("recommend.food.search.preference.policy.validation")
                .tag("result", result)
                .counter()
                .count();
    }
}
