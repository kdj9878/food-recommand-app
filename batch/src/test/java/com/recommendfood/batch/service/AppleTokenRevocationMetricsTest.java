package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class AppleTokenRevocationMetricsTest {

    @DisplayName("Apple token 철회 결과를 결과 태그별로 집계한다")
    @Test
    void recordsRevocationOutcomes() {
        var registry = new SimpleMeterRegistry();
        var metrics = new AppleTokenRevocationMetrics(registry);

        metrics.success();
        metrics.retry();
        metrics.exhausted();
        metrics.executionFailure();

        assertThat(count(registry, "success")).isEqualTo(1);
        assertThat(count(registry, "retry")).isEqualTo(1);
        assertThat(count(registry, "exhausted")).isEqualTo(1);
        assertThat(count(registry, "execution_failure")).isEqualTo(1);
    }

    private double count(SimpleMeterRegistry registry, String result) {
        return registry.get("recommend.food.apple.token.revocation")
                .tag("result", result)
                .counter()
                .count();
    }
}
