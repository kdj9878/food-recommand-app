package com.recommendfood.batch.repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.recommendfood.common.domain.searchhistory.FoodRecommendationExposureEvent;

/**
 * 추천 품질 집계를 위한 노출·선택 이벤트 읽기 저장소다.
 */
public interface FoodRecommendationExposureEventRepository
        extends JpaRepository<FoodRecommendationExposureEvent, UUID> {

    @Query("""
            select event.id
            from FoodRecommendationExposureEvent event
            where event.exposedAt < :cutoff
            order by event.exposedAt, event.id
            """)
    List<UUID> findRetentionIds(
            @Param("cutoff") Instant cutoff,
            Pageable pageable
    );

    /**
     * 보존 만료 기준보다 오래된 추천 노출 이벤트 수를 조회한다.
     *
     * @param cutoff 보존 만료 기준 시각
     * @return 삭제 대상 추천 노출 이벤트 수
     */
    long countByExposedAtLessThan(Instant cutoff);

    @Query("""
            select count(event)
            from FoodRecommendationExposureEvent event
            where event.policyVersion = :policyVersion
              and event.exposedAt >= :from
              and event.exposedAt < :to
            """)
    long countExposures(
            @Param("policyVersion") String policyVersion,
            @Param("from") Instant from,
            @Param("to") Instant to
    );

    @Query("""
            select count(event)
            from FoodRecommendationExposureEvent event
            where event.policyVersion = :policyVersion
              and event.exposedAt >= :from
              and event.exposedAt < :to
              and event.selectedAt is not null
            """)
    long countSelections(
            @Param("policyVersion") String policyVersion,
            @Param("from") Instant from,
            @Param("to") Instant to
    );

    @Query("""
            select avg(event.position)
            from FoodRecommendationExposureEvent event
            where event.policyVersion = :policyVersion
              and event.exposedAt >= :from
              and event.exposedAt < :to
              and event.selectedAt is not null
            """)
    Double averageSelectedPosition(
            @Param("policyVersion") String policyVersion,
            @Param("from") Instant from,
            @Param("to") Instant to
    );

    @Query("""
            select count(distinct event.foodId)
            from FoodRecommendationExposureEvent event
            where event.policyVersion = :policyVersion
              and event.exposedAt >= :from
              and event.exposedAt < :to
            """)
    long countDistinctFoods(
            @Param("policyVersion") String policyVersion,
            @Param("from") Instant from,
            @Param("to") Instant to
    );

    List<FoodRecommendationExposureEvent>
            findAllByMemberIdAndSelectedAtGreaterThanEqualOrderBySelectedAtAscIdAsc(
                    UUID memberId,
                    Instant selectedAt
            );
}
