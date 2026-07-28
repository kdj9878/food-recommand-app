package com.recommendfood.batch.repository;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.recommendfood.common.domain.searchhistory.FoodRecommendationQualityAggregate;

/**
 * 일별 추천 품질 집계 결과 저장소다.
 */
public interface FoodRecommendationQualityAggregateRepository
        extends JpaRepository<FoodRecommendationQualityAggregate, UUID> {

    Optional<FoodRecommendationQualityAggregate>
            findByAggregationDateAndPolicyVersion(
                    LocalDate aggregationDate,
                    String policyVersion
            );

    void deleteByAggregationDateAndPolicyVersion(
            LocalDate aggregationDate,
            String policyVersion
    );
}
