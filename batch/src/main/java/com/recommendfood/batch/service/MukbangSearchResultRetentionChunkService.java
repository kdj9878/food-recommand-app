package com.recommendfood.batch.service;

import com.recommendfood.batch.repository.MukbangSearchResultRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MukbangSearchResultRetentionChunkService {

    private final MukbangSearchResultRepository searchResultRepository;

    /**
     * 검색 조건 조합별 보존 개수를 초과한 검색 결과를 한 chunk만 삭제한다.
     *
     * @param maxResultsPerQuery 각 조합별로 보존할 최대 검색 결과 개수
     * @param deleteBatchSize 한 번에 삭제할 최대 검색 결과 개수
     * @return 삭제된 검색 결과 개수
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int cleanupChunk(int maxResultsPerQuery, int deleteBatchSize) {
        return searchResultRepository.deleteResultsOverLimitPerQuery(maxResultsPerQuery, deleteBatchSize);
    }
}
