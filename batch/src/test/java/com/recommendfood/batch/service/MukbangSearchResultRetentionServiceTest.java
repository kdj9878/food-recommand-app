package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.recommendfood.batch.config.MukbangSearchResultRetentionProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MukbangSearchResultRetentionServiceTest {

    @DisplayName("삭제된 chunk가 batch size보다 작을 때까지 반복 삭제한다")
    @Test
    void cleanupRepeatsUntilLastChunkIsSmallerThanBatchSize() {
        MukbangSearchResultRetentionProperties properties =
                new MukbangSearchResultRetentionProperties(true, "0 0 * * * *", 10, 3);
        MukbangSearchResultRetentionChunkService chunkService =
                mock(MukbangSearchResultRetentionChunkService.class);
        MukbangSearchResultRetentionService service =
                new MukbangSearchResultRetentionService(properties, chunkService);
        when(chunkService.cleanupChunk(10, 3)).thenReturn(3, 3, 1);

        int deletedCount = service.cleanup();

        assertThat(deletedCount).isEqualTo(7);
        verify(chunkService, times(3)).cleanupChunk(10, 3);
    }

    @DisplayName("보존 개수가 1보다 작으면 예외가 발생한다")
    @Test
    void cleanupThrowsExceptionWhenMaxResultsPerQueryIsInvalid() {
        MukbangSearchResultRetentionProperties properties =
                new MukbangSearchResultRetentionProperties(true, "0 0 * * * *", 0, 100);
        MukbangSearchResultRetentionChunkService chunkService =
                mock(MukbangSearchResultRetentionChunkService.class);
        MukbangSearchResultRetentionService service =
                new MukbangSearchResultRetentionService(properties, chunkService);

        assertThatThrownBy(service::cleanup)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("mukbang.search-result-retention.max-results-per-query must be at least 1.");
    }

    @DisplayName("삭제 batch size가 1보다 작으면 예외가 발생한다")
    @Test
    void cleanupThrowsExceptionWhenDeleteBatchSizeIsInvalid() {
        MukbangSearchResultRetentionProperties properties =
                new MukbangSearchResultRetentionProperties(true, "0 0 * * * *", 10, 0);
        MukbangSearchResultRetentionChunkService chunkService =
                mock(MukbangSearchResultRetentionChunkService.class);
        MukbangSearchResultRetentionService service =
                new MukbangSearchResultRetentionService(properties, chunkService);

        assertThatThrownBy(service::cleanup)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("mukbang.search-result-retention.delete-batch-size must be at least 1.");
    }
}
