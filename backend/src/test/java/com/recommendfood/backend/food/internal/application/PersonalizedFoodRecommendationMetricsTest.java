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

        metrics.recordUnauthenticated();
        metrics.recordSuccess();
        metrics.recordEmpty();
        metrics.recordDisabledFallback();
        metrics.recordFailureFallback();
        metrics.recordFailure();

        assertThat(count(registry, "unauthenticated")).isEqualTo(1);
        assertThat(count(registry, "personalized_success")).isEqualTo(1);
        assertThat(count(registry, "empty")).isEqualTo(1);
        assertThat(count(registry, "disabled_fallback")).isEqualTo(1);
        assertThat(count(registry, "failure_fallback")).isEqualTo(1);
        assertThat(count(registry, "failure")).isEqualTo(1);
    }

    private double count(SimpleMeterRegistry registry, String result) {
        return registry.get("recommend.food.recommendation.requests")
                .tag("result", result)
                .counter()
                .count();
    }
}
