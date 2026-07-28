package com.recommendfood.common.domain.searchhistory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class FoodSearchPreferenceAggregationRunTest {

    @Test
    void createsAggregationRun() {
        Instant calculatedAt = Instant.parse("2026-07-01T00:00:00Z");
        Instant completedAt = Instant.parse("2026-07-01T00:10:00Z");

        FoodSearchPreferenceAggregationRun run =
                FoodSearchPreferenceAggregationRun.create(
                        " v2 ",
                        calculatedAt,
                        completedAt,
                        FoodSearchPreferenceAggregationRunStatus.COMPLETED
                );

        assertThat(run.getPolicyVersion()).isEqualTo("v2");
        assertThat(run.getCalculatedAt()).isEqualTo(calculatedAt);
        assertThat(run.getCompletedAt()).isEqualTo(completedAt);
        assertThat(run.getStatus())
                .isEqualTo(FoodSearchPreferenceAggregationRunStatus.COMPLETED);
    }

    @Test
    void rejectsMissingValues() {
        Instant now = Instant.now();

        assertThatThrownBy(() -> FoodSearchPreferenceAggregationRun.create(
                " ",
                now,
                now,
                FoodSearchPreferenceAggregationRunStatus.COMPLETED
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> FoodSearchPreferenceAggregationRun.create(
                "v1",
                null,
                now,
                FoodSearchPreferenceAggregationRunStatus.COMPLETED
        )).isInstanceOf(IllegalArgumentException.class);
    }
}
