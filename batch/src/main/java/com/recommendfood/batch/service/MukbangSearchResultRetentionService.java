package com.recommendfood.batch.service;

import com.recommendfood.batch.config.MukbangSearchResultRetentionProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class MukbangSearchResultRetentionService {

    private final MukbangSearchResultRetentionProperties properties;
    private final MukbangSearchResultRetentionChunkService chunkService;

    /**
     * 검색 조건 조합별 보존 개수를 초과한 검색 결과를 삭제한다.
     *
     * @return 삭제된 검색 결과 개수
     */
    public int cleanup() {
        validateConfiguration();
        int totalDeletedCount = 0;
        int deletedCount;
        do {
            deletedCount = chunkService.cleanupChunk(
                    properties.maxResultsPerQuery(),
                    properties.deleteBatchSize()
            );
            totalDeletedCount += deletedCount;
        } while (deletedCount == properties.deleteBatchSize());
        return totalDeletedCount;
    }

    private void validateConfiguration() {
        if (properties.maxResultsPerQuery() < 1) {
            throw new IllegalStateException(
                    "mukbang.search-result-retention.max-results-per-query must be at least 1."
            );
        }
        if (properties.deleteBatchSize() < 1) {
            throw new IllegalStateException(
                    "mukbang.search-result-retention.delete-batch-size must be at least 1."
            );
        }
    }
}
