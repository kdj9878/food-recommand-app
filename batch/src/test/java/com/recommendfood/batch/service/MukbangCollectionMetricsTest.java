package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class MukbangCollectionMetricsTest {

    @Test
    void recordsSuccessfulCollectionWithoutHighCardinalityTags() {
        var registry = new SimpleMeterRegistry();
        var metrics = new MukbangCollectionMetrics(registry);

        metrics.recordSuccess(new MukbangCollectionResult(3, 12, 301), Duration.ofMillis(250));

        assertThat(counter(registry, MukbangCollectionMetrics.EXECUTION_METRIC, "result", "success")).isEqualTo(1);
        assertThat(counter(registry, MukbangCollectionMetrics.FOOD_METRIC)).isEqualTo(3);
        assertThat(counter(registry, MukbangCollectionMetrics.VIDEO_METRIC)).isEqualTo(12);
        assertThat(counter(registry, MukbangCollectionMetrics.QUOTA_METRIC)).isEqualTo(301);
        assertThat(registry.get(MukbangCollectionMetrics.DURATION_METRIC)
                .tag("result", "success")
                .timer()
                .totalTime(java.util.concurrent.TimeUnit.MILLISECONDS)).isEqualTo(250);
        assertThat(registry.getMeters())
                .allSatisfy(meter -> assertThat(meter.getId().getTags())
                        .allSatisfy(tag -> assertThat(tag.getKey()).isEqualTo("result")));
    }

    @Test
    void recordsFailedCollectionSeparately() {
        var registry = new SimpleMeterRegistry();
        var metrics = new MukbangCollectionMetrics(registry);

        metrics.recordFailure(Duration.ofMillis(40));

        assertThat(counter(registry, MukbangCollectionMetrics.EXECUTION_METRIC, "result", "failure")).isEqualTo(1);
        assertThat(registry.get(MukbangCollectionMetrics.DURATION_METRIC)
                .tag("result", "failure")
                .timer()
                .count()).isEqualTo(1);
    }

    private double counter(SimpleMeterRegistry registry, String name, String... tags) {
        return registry.get(name).tags(tags).counter().count();
    }
}
