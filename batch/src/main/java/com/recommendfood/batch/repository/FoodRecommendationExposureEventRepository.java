package com.recommendfood.batch.repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.recommendfood.common.domain.searchhistory.FoodRecommendationExposureEvent;
import com.recommendfood.common.domain.searchhistory.FoodRecommendationType;

/**
 * 추천 품질 집계를 위한 노출·선택 이벤트 읽기 저장소다.
 */
public interface FoodRecommendationExposureEventRepository
        extends JpaRepository<FoodRecommendationExposureEvent, UUID> {

    /**
     * 기준 시각보다 오래된 노출 이벤트 식별자를 오래된 순서로 조회한다.
     *
     * @param cutoff 삭제 대상에서 제외되는 보존 경계 시각
     * @param pageable 조회할 최대 건수와 페이지 정보
     * @return 노출 시각과 식별자 오름차순으로 정렬된 삭제 대상 식별자
     */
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

    /**
     * 정책 버전의 반개구간 {@code [from, to)} 내 추천 노출 수를 조회한다.
     *
     * @param policyVersion 추천 정책 버전
     * @param recommendationType 공통 또는 개인화 추천 유형
     * @param from 집계에 포함되는 시작 시각
     * @param to 집계에서 제외되는 종료 시각
     * @return 조건에 해당하는 추천 노출 수
     */
    @Query("""
            select count(event)
            from FoodRecommendationExposureEvent event
            where event.policyVersion = :policyVersion
              and event.recommendationType = :recommendationType
              and event.exposedAt >= :from
              and event.exposedAt < :to
            """)
    long countExposures(
            @Param("policyVersion") String policyVersion,
            @Param("recommendationType") FoodRecommendationType recommendationType,
            @Param("from") Instant from,
            @Param("to") Instant to
    );

    /**
     * 정책 버전의 반개구간 {@code [from, to)} 내 선택으로 이어진 추천 노출 수를 조회한다.
     *
     * @param policyVersion 추천 정책 버전
     * @param recommendationType 공통 또는 개인화 추천 유형
     * @param from 집계에 포함되는 시작 시각
     * @param to 집계에서 제외되는 종료 시각
     * @return 선택 시각이 기록된 추천 노출 수
     */
    @Query("""
            select count(event)
            from FoodRecommendationExposureEvent event
            where event.policyVersion = :policyVersion
              and event.recommendationType = :recommendationType
              and event.exposedAt >= :from
              and event.exposedAt < :to
              and event.selectedAt is not null
            """)
    long countSelections(
            @Param("policyVersion") String policyVersion,
            @Param("recommendationType") FoodRecommendationType recommendationType,
            @Param("from") Instant from,
            @Param("to") Instant to
    );

    /**
     * 정책 버전의 반개구간 {@code [from, to)} 내 선택된 추천의 평균 노출 순위를 조회한다.
     *
     * @param policyVersion 추천 정책 버전
     * @param recommendationType 공통 또는 개인화 추천 유형
     * @param from 집계에 포함되는 시작 시각
     * @param to 집계에서 제외되는 종료 시각
     * @return 선택된 추천의 평균 순위, 대상이 없으면 {@code null}
     */
    @Query("""
            select avg(event.position)
            from FoodRecommendationExposureEvent event
            where event.policyVersion = :policyVersion
              and event.recommendationType = :recommendationType
              and event.exposedAt >= :from
              and event.exposedAt < :to
              and event.selectedAt is not null
            """)
    Double averageSelectedPosition(
            @Param("policyVersion") String policyVersion,
            @Param("recommendationType") FoodRecommendationType recommendationType,
            @Param("from") Instant from,
            @Param("to") Instant to
    );

    /**
     * 정책 버전의 반개구간 {@code [from, to)}에 노출된 고유 음식 수를 조회한다.
     *
     * @param policyVersion 추천 정책 버전
     * @param recommendationType 공통 또는 개인화 추천 유형
     * @param from 집계에 포함되는 시작 시각
     * @param to 집계에서 제외되는 종료 시각
     * @return 한 번 이상 노출된 고유 음식 수
     */
    @Query("""
            select count(distinct event.foodId)
            from FoodRecommendationExposureEvent event
            where event.policyVersion = :policyVersion
              and event.recommendationType = :recommendationType
              and event.exposedAt >= :from
              and event.exposedAt < :to
            """)
    long countDistinctFoods(
            @Param("policyVersion") String policyVersion,
            @Param("recommendationType") FoodRecommendationType recommendationType,
            @Param("from") Instant from,
            @Param("to") Instant to
    );

    /**
     * 회원이 기준 시각 이후 선택한 추천 노출 이벤트를 선택 시각순으로 조회한다.
     *
     * @param memberId 회원 식별자
     * @param selectedAt 조회에 포함되는 선택 시작 시각
     * @return 선택 시각과 식별자 오름차순으로 정렬된 이벤트
     */
    List<FoodRecommendationExposureEvent>
            findAllByMemberIdAndSelectedAtGreaterThanEqualOrderBySelectedAtAscIdAsc(
                    UUID memberId,
                    Instant selectedAt
            );
}
