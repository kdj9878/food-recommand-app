package com.recommendfood.backend.food.internal.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class PersonalizedFoodRecommendationMetricsTest {

    @DisplayName("개인화 추천 처리 결과를 결과 태그별로 집계한다")
    @Test
    void recordsPersonalizedRecommendationOutcomes() {
        var registry = new SimpleMeterRegistry();
        var metrics = new PersonalizedFoodRecommendationMetrics(registry);
        long startedAtNanos = System.nanoTime();

        metrics.recordCommonUnauthenticated();
        metrics.recordCommonNoConsent();
        metrics.recordSuccess(startedAtNanos, 10, 2);
        metrics.recordEmpty(startedAtNanos);
        metrics.recordDisabledFallback(startedAtNanos, 2);
        metrics.recordFailureFallback(startedAtNanos, 8, 2);
        metrics.recordFailure(startedAtNanos, 7);

        assertThat(count(registry, "common_unauthenticated")).isEqualTo(1);
        assertThat(count(registry, "common_no_consent")).isEqualTo(1);
        assertThat(count(registry, "personalized_success")).isEqualTo(1);
        assertThat(count(registry, "empty")).isEqualTo(1);
        assertThat(count(registry, "disabled_fallback")).isEqualTo(1);
        assertThat(count(registry, "failure_fallback")).isEqualTo(1);
        assertThat(count(registry, "failure")).isEqualTo(1);
        assertThat(registry.get("recommend.food.recommendation.duration")
                .tag("result", "personalized_success")
                .timer()
                .count()).isEqualTo(1);
        assertThat(summaryTotal(
                registry,
                "recommend.food.recommendation.candidates",
                "personalized_success"
        )).isEqualTo(10);
        assertThat(summaryTotal(
                registry,
                "recommend.food.recommendation.results",
                "personalized_success"
        )).isEqualTo(2);
        assertThat(summaryTotal(
                registry,
                "recommend.food.recommendation.results",
                "failure"
        )).isZero();
    }

    private double count(SimpleMeterRegistry registry, String result) {
        return registry.get("recommend.food.recommendation.requests")
                .tag("result", result)
                .counter()
                .count();
    }

    private double summaryTotal(
            SimpleMeterRegistry registry,
            String metricName,
            String result
    ) {
        return registry.get(metricName)
                .tag("result", result)
                .summary()
                .totalAmount();
    }
}
