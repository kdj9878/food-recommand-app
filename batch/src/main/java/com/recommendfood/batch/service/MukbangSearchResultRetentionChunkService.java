package com.recommendfood.batch.service;

import java.util.Map;

import com.recommendfood.batch.repository.MukbangSearchResultRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 검색 조건별 보존 한도를 초과한 먹방 검색 결과를 독립 트랜잭션으로 한 chunk 삭제한다.
 */
@Service
@RequiredArgsConstructor
public class MukbangSearchResultRetentionChunkService {

    private final MukbangSearchResultRepository searchResultRepository;

    /**
     * 검색 조건 조합별 보존 개수를 초과한 검색 결과를 한 chunk만 삭제한다.
     *
     * @param maxResultsPerQuery 각 조합별로 보존할 최대 검색 결과 개수
     * @param deleteBatchSize 한 번에 삭제할 최대 검색 결과 개수
     * @return 이 독립 트랜잭션에서 삭제한 검색 결과 수
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int cleanupChunk(int maxResultsPerQuery, int deleteBatchSize) {
        int deleted = searchResultRepository.deleteResultsOverLimitPerQuery(maxResultsPerQuery, deleteBatchSize);
        BatchProcessingRecorder.add(Map.of("deletedResults", (long) deleted));
        return deleted;
    }
}
