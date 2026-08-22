package com.recommendfood.batch.service;

import com.recommendfood.batch.config.MukbangSearchResultRetentionProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 검색 조건별 먹방 검색 결과가 설정된 보존 한도를 넘지 않도록 정리한다.
 *
 * <p>각 chunk는 독립 트랜잭션으로 커밋되며, 마지막 삭제 건수가 설정된 batch 크기보다
 * 작아질 때까지 반복한다. 후속 chunk가 실패해도 앞서 커밋된 삭제 결과는 유지된다.</p>
 */
@Service
@RequiredArgsConstructor
public class MukbangSearchResultRetentionService {

    private final MukbangSearchResultRetentionProperties properties;
    private final MukbangSearchResultRetentionChunkService chunkService;

    /**
     * 검색 조건 조합별 보존 개수를 초과한 검색 결과를 삭제한다.
     *
     * @return 모든 독립 트랜잭션에서 삭제한 검색 결과 수의 합계
     * @throws IllegalStateException 보존 개수나 삭제 batch 크기가 1보다 작은 경우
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
