package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.times;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.recommendfood.batch.config.FoodSearchHistoryRetentionProperties;
import com.recommendfood.batch.config.FoodSearchPreferenceAggregationProperties;
import com.recommendfood.batch.repository.FoodSearchPreferenceAggregationRunRepository;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceAggregationRunStatus;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;

class FoodSearchHistoryRetentionServiceTest {

    private static final Instant REQUESTED_AT =
            Instant.parse("2026-07-28T00:00:00Z");
    private static final Instant CUTOFF =
            Instant.parse("2026-04-29T00:00:00Z");

    @Test
    void skipsDeletionWithoutCompletedAggregation() {
        FoodSearchPreferenceAggregationRunRepository repository =
                mock(FoodSearchPreferenceAggregationRunRepository.class);
        FoodSearchHistoryRetentionChunkService chunkService =
                mock(FoodSearchHistoryRetentionChunkService.class);
        FoodSearchHistoryRetentionService service =
                service(repository, chunkService);

        FoodSearchHistoryRetentionService.Result result =
                service.retain(REQUESTED_AT);

        assertThat(result.skipped()).isTrue();
        assertThat(result.cutoff()).isEqualTo(CUTOFF);
        verify(chunkService, never()).deleteSessionChunk(any(), anyInt());
    }

    @Test
    void deletesEverySourceInChunksAfterAggregation() {
        FoodSearchPreferenceAggregationRunRepository repository =
                mock(FoodSearchPreferenceAggregationRunRepository.class);
        FoodSearchHistoryRetentionChunkService chunkService =
                mock(FoodSearchHistoryRetentionChunkService.class);
        when(repository
                .existsByPolicyVersionAndStatusAndCalculatedAtGreaterThanEqual(
                        "v1",
                        FoodSearchPreferenceAggregationRunStatus.COMPLETED,
                        CUTOFF
                )).thenReturn(true);
        when(chunkService.deleteExposureChunk(CUTOFF, 2))
                .thenReturn(2, 1);
        when(chunkService.deleteSelectionChunk(CUTOFF, 2))
                .thenReturn(1);
        when(chunkService.deleteSessionChunk(CUTOFF, 2))
                .thenReturn(2, 2, 0);

        FoodSearchHistoryRetentionService.Result result =
                service(repository, chunkService).retain(REQUESTED_AT);

        assertThat(result.skipped()).isFalse();
        assertThat(result.exposureCount()).isEqualTo(3);
        assertThat(result.selectionCount()).isEqualTo(1);
        assertThat(result.sessionCount()).isEqualTo(4);
        verify(chunkService, times(2)).deleteExposureChunk(CUTOFF, 2);
        verify(chunkService).deleteSelectionChunk(CUTOFF, 2);
        verify(chunkService, times(3)).deleteSessionChunk(CUTOFF, 2);
    }

    private FoodSearchHistoryRetentionService service(
            FoodSearchPreferenceAggregationRunRepository repository,
            FoodSearchHistoryRetentionChunkService chunkService
    ) {
        FoodSearchHistoryRetentionProperties properties =
                new FoodSearchHistoryRetentionProperties(
                        true,
                        "0 0 6 * * *",
                        Duration.ofDays(90),
                        2
                );
        FoodSearchPreferenceAggregationProperties aggregationProperties =
                mock(FoodSearchPreferenceAggregationProperties.class);
        when(aggregationProperties.policyVersion()).thenReturn("v1");
        FoodSearchDataLifecycleBacklogService backlogService =
                mock(FoodSearchDataLifecycleBacklogService.class);
        when(backlogService.history(any())).thenReturn(
                new FoodSearchDataLifecycleBacklogService.HistoryBacklog(0, 0, 0)
        );
        return new FoodSearchHistoryRetentionService(
                properties,
                aggregationProperties,
                repository,
                chunkService,
                new FoodSearchDataLifecycleMetrics(new SimpleMeterRegistry()),
                backlogService
        );
    }
}
