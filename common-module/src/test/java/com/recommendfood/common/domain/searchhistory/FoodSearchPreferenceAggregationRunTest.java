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

    @Test
    void updatesRetryResult() {
        Instant calculatedAt = Instant.parse("2026-07-01T00:00:00Z");
        Instant firstCompletedAt = Instant.parse("2026-07-01T00:10:00Z");
        Instant retryCompletedAt = Instant.parse("2026-07-01T00:20:00Z");
        FoodSearchPreferenceAggregationRun run =
                FoodSearchPreferenceAggregationRun.create(
                        "v2",
                        calculatedAt,
                        firstCompletedAt,
                        FoodSearchPreferenceAggregationRunStatus.FAILED
                );

        run.updateResult(
                retryCompletedAt,
                FoodSearchPreferenceAggregationRunStatus.COMPLETED
        );

        assertThat(run.getCalculatedAt()).isEqualTo(calculatedAt);
        assertThat(run.getCompletedAt()).isEqualTo(retryCompletedAt);
        assertThat(run.getStatus())
                .isEqualTo(FoodSearchPreferenceAggregationRunStatus.COMPLETED);
    }

    @Test
    void rejectsMissingRetryResult() {
        Instant now = Instant.parse("2026-07-01T00:00:00Z");
        FoodSearchPreferenceAggregationRun run =
                FoodSearchPreferenceAggregationRun.create(
                        "v2",
                        now,
                        now,
                        FoodSearchPreferenceAggregationRunStatus.FAILED
                );

        assertThatThrownBy(() -> run.updateResult(
                null,
                FoodSearchPreferenceAggregationRunStatus.COMPLETED
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> run.updateResult(now, null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
