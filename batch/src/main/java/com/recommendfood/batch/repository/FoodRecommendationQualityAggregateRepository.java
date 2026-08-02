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

    /**
     * 집계 일자와 정책 버전이 일치하는 추천 품질 결과를 조회한다.
     *
     * @param aggregationDate 집계 기준 일자
     * @param policyVersion 추천 정책 버전
     * @return 일치하는 집계 결과, 없으면 빈 값
     */
    Optional<FoodRecommendationQualityAggregate>
            findByAggregationDateAndPolicyVersion(
                    LocalDate aggregationDate,
                    String policyVersion
            );

    /**
     * 집계 일자와 정책 버전이 일치하는 기존 추천 품질 결과를 삭제한다.
     *
     * @param aggregationDate 집계 기준 일자
     * @param policyVersion 추천 정책 버전
     */
    void deleteByAggregationDateAndPolicyVersion(
            LocalDate aggregationDate,
            String policyVersion
    );

    /**
     * 보호 정책을 제외하고 기준 일자보다 오래된 집계 식별자를 조회한다.
     *
     * @param cutoff 삭제 대상에서 제외되는 보존 경계 일자
     * @param protectedVersions 삭제하지 않을 활성·롤백 정책 버전
     * @param pageable 조회할 최대 건수와 페이지 정보
     * @return 집계 일자와 식별자 오름차순으로 정렬된 삭제 대상 식별자
     */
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

    /**
     * 보호 정책을 제외한 만료 추천 품질 집계 수를 조회한다.
     *
     * @param cutoff 보존 만료 기준 일자
     * @param protectedVersions 활성·롤백 보호 정책 버전
     * @return 삭제 대상 추천 품질 집계 수
     */
    @Query("""
            select count(aggregate)
            from FoodRecommendationQualityAggregate aggregate
            where aggregate.aggregationDate < :cutoff
              and aggregate.policyVersion not in :protectedVersions
            """)
    long countRetentionTargets(
            @Param("cutoff") LocalDate cutoff,
            @Param("protectedVersions") List<String> protectedVersions
    );
}
