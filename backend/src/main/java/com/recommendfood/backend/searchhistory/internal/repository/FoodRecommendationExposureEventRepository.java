package com.recommendfood.backend.searchhistory.internal.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.recommendfood.common.domain.searchhistory.FoodRecommendationExposureEvent;

/**
 * 추천 노출 및 선택 품질 이벤트 저장소다.
 */
public interface FoodRecommendationExposureEventRepository
        extends JpaRepository<FoodRecommendationExposureEvent, UUID> {

    Optional<FoodRecommendationExposureEvent>
            findByExposureIdAndMemberIdAndFoodIdAndPosition(
                    UUID exposureId,
                    UUID memberId,
                    long foodId,
                    int position
            );

    Optional<FoodRecommendationExposureEvent> findByMemberIdAndSelectionEventId(
            UUID memberId,
            UUID selectionEventId
    );

    List<FoodRecommendationExposureEvent> findAllByExposureId(UUID exposureId);
}
