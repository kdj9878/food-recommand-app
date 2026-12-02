package com.recommendfood.batch.service;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.Map;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.batch.repository.FoodRecommendationQualityAggregateRepository;

/**
 * 만료된 추천 품질 집계를 한 chunk씩 삭제한다.
 *
 * <p>각 호출은 {@link Propagation#REQUIRES_NEW} 트랜잭션에서 커밋된다. 따라서 후속 chunk
 * 처리에 실패해도 이미 삭제한 chunk는 유지되며, 작업을 재시도하면 남아 있는 데이터부터 처리한다.
 */
@Service
public class FoodRecommendationQualityRetentionChunkService {

    private final FoodRecommendationQualityAggregateRepository repository;

    /**
     * 추천 품질 집계 저장소를 사용하는 chunk 삭제 서비스를 생성한다.
     *
     * @param repository 추천 품질 집계 저장소
     */
    public FoodRecommendationQualityRetentionChunkService(
            FoodRecommendationQualityAggregateRepository repository
    ) {
        this.repository = repository;
    }

    /**
     * 보호 정책 버전을 제외하고 기준 일자보다 오래된 집계를 최대 {@code chunkSize}건 삭제한다.
     *
     * @param cutoff 삭제 대상에서 제외되는 보존 경계 일자
     * @param protectedVersions 삭제하지 않을 활성·롤백 정책 버전
     * @param chunkSize 한 트랜잭션에서 삭제할 최대 행 수
     * @return 이 트랜잭션에서 삭제한 행 수
     */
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
        BatchProcessingRecorder.add(Map.of("deletedAggregates", (long) ids.size()));
        return ids.size();
    }
}
