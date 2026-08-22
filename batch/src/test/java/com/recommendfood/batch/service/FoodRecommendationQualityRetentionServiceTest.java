package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.Period;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.recommendfood.batch.config.FoodRecommendationQualityRetentionProperties;
import com.recommendfood.batch.config.FoodSearchPreferenceAggregationProperties;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class FoodRecommendationQualityRetentionServiceTest {

    @Test
    void protectsActiveAndRollbackPoliciesWhileDeletingInChunks() {
        FoodRecommendationQualityRetentionChunkService chunkService =
                mock(FoodRecommendationQualityRetentionChunkService.class);
        FoodSearchPreferenceAggregationProperties aggregationProperties =
                mock(FoodSearchPreferenceAggregationProperties.class);
        when(aggregationProperties.policyVersion()).thenReturn("v3");
        LocalDate cutoff = LocalDate.of(2024, 7, 28);
        when(chunkService.deleteChunk(
                cutoff,
                List.of("v2", "v3"),
                2
        )).thenReturn(2, 1);
        var service = new FoodRecommendationQualityRetentionService(
                new FoodRecommendationQualityRetentionProperties(
                        true,
                        "0 30 6 * * *",
                        Period.ofMonths(24),
                        2,
                        List.of("v2", "v2", " ")
                ),
                aggregationProperties,
                chunkService,
                new FoodSearchDataLifecycleMetrics(new SimpleMeterRegistry()),
                mock(FoodSearchDataLifecycleBacklogService.class)
        );

        int deleted = service.retain(LocalDate.of(2026, 7, 28));

        assertThat(deleted).isEqualTo(3);
        verify(chunkService, times(2)).deleteChunk(
                cutoff,
                List.of("v2", "v3"),
                2
        );
    }
}
