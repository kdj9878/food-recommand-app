package com.recommendfood.batch.service;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.batch.repository.FoodRecommendationQualityAggregateRepository;

/**
 * 만료된 추천 품질 집계를 독립 트랜잭션으로 한 chunk 삭제한다.
 */
@Service
public class FoodRecommendationQualityRetentionChunkService {

    private final FoodRecommendationQualityAggregateRepository repository;

    public FoodRecommendationQualityRetentionChunkService(
            FoodRecommendationQualityAggregateRepository repository
    ) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int deleteChunk(
            LocalDate cutoff,
            List<String> protectedVersions,
            int chunkSize
    ) {
        List<UUID> ids = repository.findRetentionIds(
                cutoff,
                protectedVersions,
                PageRequest.of(0, chunkSize)
        );
        repository.deleteAllByIdInBatch(ids);
        return ids.size();
    }
}
