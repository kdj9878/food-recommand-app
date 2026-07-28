package com.recommendfood.batch.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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

    @Query("""
            select aggregate.id
            from FoodRecommendationQualityAggregate aggregate
            where aggregate.aggregationDate < :cutoff
              and aggregate.policyVersion not in :protectedVersions
            order by aggregate.aggregationDate, aggregate.id
            """)
    List<UUID> findRetentionIds(
            @Param("cutoff") LocalDate cutoff,
            @Param("protectedVersions") List<String> protectedVersions,
            Pageable pageable
    );
}
