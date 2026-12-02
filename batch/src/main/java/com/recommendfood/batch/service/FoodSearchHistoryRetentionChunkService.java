package com.recommendfood.batch.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.Map;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.batch.repository.FoodRecommendationExposureEventRepository;
import com.recommendfood.batch.repository.FoodSearchSessionBatchRepository;
import com.recommendfood.batch.repository.FoodSelectionEventBatchRepository;

/**
 * 만료된 검색 이력 원본을 종류별로 한 chunk씩 삭제한다.
 *
 * <p>각 삭제는 {@link Propagation#REQUIRES_NEW} 트랜잭션에서 커밋된다. 따라서 후속 chunk
 * 처리에 실패해도 이미 삭제한 chunk는 유지되며, 작업을 재시도하면 남아 있는 데이터부터 처리한다.
 */
@Service
public class FoodSearchHistoryRetentionChunkService {

    private final FoodRecommendationExposureEventRepository exposureRepository;
    private final FoodSelectionEventBatchRepository selectionRepository;
    private final FoodSearchSessionBatchRepository sessionRepository;

    /**
     * 검색 이력 원본별 저장소를 사용하는 chunk 삭제 서비스를 생성한다.
     *
     * @param exposureRepository 추천 노출 이벤트 저장소
     * @param selectionRepository 음식 선택 이벤트 저장소
     * @param sessionRepository 검색 세션 저장소
     */
    public FoodSearchHistoryRetentionChunkService(
            FoodRecommendationExposureEventRepository exposureRepository,
            FoodSelectionEventBatchRepository selectionRepository,
            FoodSearchSessionBatchRepository sessionRepository
    ) {
        this.exposureRepository = exposureRepository;
        this.selectionRepository = selectionRepository;
        this.sessionRepository = sessionRepository;
    }

    /**
     * 기준 시각보다 오래된 추천 노출 이벤트를 최대 {@code chunkSize}건 삭제한다.
     *
     * @param cutoff 삭제 대상에서 제외되는 보존 경계 시각
     * @param chunkSize 한 트랜잭션에서 삭제할 최대 행 수
     * @return 이 트랜잭션에서 삭제한 행 수
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int deleteExposureChunk(Instant cutoff, int chunkSize) {
        List<UUID> ids = exposureRepository.findRetentionIds(
                cutoff,
                PageRequest.of(0, chunkSize)
        );
        exposureRepository.deleteAllByIdInBatch(ids);
        BatchProcessingRecorder.add(Map.of("deletedExposures", (long) ids.size()));
        return ids.size();
    }

    /**
     * 기준 시각보다 오래된 음식 선택 이벤트를 최대 {@code chunkSize}건 삭제한다.
     *
     * @param cutoff 삭제 대상에서 제외되는 보존 경계 시각
     * @param chunkSize 한 트랜잭션에서 삭제할 최대 행 수
     * @return 이 트랜잭션에서 삭제한 행 수
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int deleteSelectionChunk(Instant cutoff, int chunkSize) {
        List<UUID> ids = selectionRepository.findRetentionIds(
                cutoff,
                PageRequest.of(0, chunkSize)
        );
        selectionRepository.deleteAllByIdInBatch(ids);
        BatchProcessingRecorder.add(Map.of("deletedSelections", (long) ids.size()));
        return ids.size();
    }

    /**
     * 기준 시각보다 오래된 검색 세션을 최대 {@code chunkSize}건 삭제한다.
     *
     * @param cutoff 삭제 대상에서 제외되는 보존 경계 시각
     * @param chunkSize 한 트랜잭션에서 삭제할 최대 행 수
     * @return 이 트랜잭션에서 삭제한 행 수
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int deleteSessionChunk(Instant cutoff, int chunkSize) {
        List<UUID> ids = sessionRepository.findRetentionIds(
                cutoff,
                PageRequest.of(0, chunkSize)
        );
        sessionRepository.deleteAllByIdInBatch(ids);
        BatchProcessingRecorder.add(Map.of("deletedSessions", (long) ids.size()));
        return ids.size();
    }
}
