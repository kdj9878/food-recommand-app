package com.recommendfood.batch.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.batch.repository.FoodRecommendationExposureEventRepository;
import com.recommendfood.batch.repository.FoodRecommendationQualityAggregateRepository;
import com.recommendfood.batch.repository.FoodSearchSessionBatchRepository;
import com.recommendfood.batch.repository.FoodSelectionEventBatchRepository;

/**
 * 보존 기간이 지나 삭제 대상이 된 검색 이력 원본과 추천 품질 집계 수를 조회한다.
 */
@Service
public class FoodSearchDataLifecycleBacklogService {

    private final FoodRecommendationExposureEventRepository exposureRepository;
    private final FoodSelectionEventBatchRepository selectionRepository;
    private final FoodSearchSessionBatchRepository sessionRepository;
    private final FoodRecommendationQualityAggregateRepository qualityRepository;

    /**
     * 데이터 유형별 저장소를 사용하는 수명 주기 backlog 조회 서비스를 생성한다.
     *
     * @param exposureRepository 추천 노출 이벤트 저장소
     * @param selectionRepository 음식 선택 이벤트 저장소
     * @param sessionRepository 검색 세션 저장소
     * @param qualityRepository 추천 품질 집계 저장소
     */
    public FoodSearchDataLifecycleBacklogService(
            FoodRecommendationExposureEventRepository exposureRepository,
            FoodSelectionEventBatchRepository selectionRepository,
            FoodSearchSessionBatchRepository sessionRepository,
            FoodRecommendationQualityAggregateRepository qualityRepository
    ) {
        this.exposureRepository = exposureRepository;
        this.selectionRepository = selectionRepository;
        this.sessionRepository = sessionRepository;
        this.qualityRepository = qualityRepository;
    }

    /**
     * 검색 이력 원본 유형별 삭제 대상 수를 조회한다.
     *
     * @param cutoff 보존 만료 기준 시각
     * @return 추천 노출, 검색 선택과 검색 세션의 삭제 대상 수
     */
    @Transactional(readOnly = true)
    public HistoryBacklog history(Instant cutoff) {
        return new HistoryBacklog(
                exposureRepository.countByExposedAtLessThan(cutoff),
                selectionRepository.countByOccurredAtLessThan(cutoff),
                sessionRepository.countBySearchedAtLessThan(cutoff)
        );
    }

    /**
     * 보호 정책을 제외한 추천 품질 집계 삭제 대상 수를 조회한다.
     *
     * @param cutoff 보존 만료 기준 일자
     * @param protectedVersions 활성·롤백 보호 정책 버전
     * @return 추천 품질 집계 삭제 대상 수
     */
    @Transactional(readOnly = true)
    public long quality(LocalDate cutoff, List<String> protectedVersions) {
        return qualityRepository.countRetentionTargets(cutoff, protectedVersions);
    }

    /**
     * 검색 이력 원본 유형별 삭제 대상 수
     *
     * @param exposureCount 추천 노출 이벤트 수
     * @param selectionCount 검색 선택 이벤트 수
     * @param sessionCount 검색 세션 수
     */
    public record HistoryBacklog(
            long exposureCount,
            long selectionCount,
            long sessionCount
    ) {
    }
}
