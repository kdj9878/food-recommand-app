package com.recommendfood.backend.searchhistory.internal.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class FoodSearchPreferenceCacheMetricsTest {

    @DisplayName("검색 선호도 캐시 결과와 장애를 결과 태그별로 집계한다")
    @Test
    void recordsCacheOutcomes() {
        var registry = new SimpleMeterRegistry();
        var metrics = new FoodSearchPreferenceCacheMetrics(registry);

        metrics.recordHit();
        metrics.recordMiss();
        metrics.recordReadFailure();
        metrics.recordWriteFailure();

        assertThat(count(registry, "hit")).isEqualTo(1);
        assertThat(count(registry, "miss")).isEqualTo(1);
        assertThat(count(registry, "read_failure")).isEqualTo(1);
        assertThat(count(registry, "write_failure")).isEqualTo(1);
    }

    private double count(SimpleMeterRegistry registry, String result) {
        return registry.get("recommend.food.search.preference.cache.requests")
                .tag("result", result)
                .counter()
                .count();
    }
}
