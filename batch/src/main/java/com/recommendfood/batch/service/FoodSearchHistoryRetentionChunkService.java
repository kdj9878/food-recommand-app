package com.recommendfood.batch.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.batch.repository.FoodRecommendationExposureEventRepository;
import com.recommendfood.batch.repository.FoodSearchSessionBatchRepository;
import com.recommendfood.batch.repository.FoodSelectionEventBatchRepository;

/**
 * 검색 이력 원본을 종류별 독립 트랜잭션으로 한 chunk 삭제한다.
 */
@Service
public class FoodSearchHistoryRetentionChunkService {

    private final FoodRecommendationExposureEventRepository exposureRepository;
    private final FoodSelectionEventBatchRepository selectionRepository;
    private final FoodSearchSessionBatchRepository sessionRepository;

    public FoodSearchHistoryRetentionChunkService(
            FoodRecommendationExposureEventRepository exposureRepository,
            FoodSelectionEventBatchRepository selectionRepository,
            FoodSearchSessionBatchRepository sessionRepository
    ) {
        this.exposureRepository = exposureRepository;
        this.selectionRepository = selectionRepository;
        this.sessionRepository = sessionRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int deleteExposureChunk(Instant cutoff, int chunkSize) {
        List<UUID> ids = exposureRepository.findRetentionIds(
                cutoff,
                PageRequest.of(0, chunkSize)
        );
        exposureRepository.deleteAllByIdInBatch(ids);
        return ids.size();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int deleteSelectionChunk(Instant cutoff, int chunkSize) {
        List<UUID> ids = selectionRepository.findRetentionIds(
                cutoff,
                PageRequest.of(0, chunkSize)
        );
        selectionRepository.deleteAllByIdInBatch(ids);
        return ids.size();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int deleteSessionChunk(Instant cutoff, int chunkSize) {
        List<UUID> ids = sessionRepository.findRetentionIds(
                cutoff,
                PageRequest.of(0, chunkSize)
        );
        sessionRepository.deleteAllByIdInBatch(ids);
        return ids.size();
    }
}
