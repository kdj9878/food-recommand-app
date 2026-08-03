package com.recommendfood.batch.repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.recommendfood.common.domain.searchhistory.FoodSearchSession;

/**
 * 집계 대상 음식 검색 세션을 조회한다.
 */
public interface FoodSearchSessionBatchRepository
        extends JpaRepository<FoodSearchSession, UUID> {

    /**
     * 기준 시각보다 오래된 검색 세션 식별자를 오래된 순서로 조회한다.
     *
     * @param cutoff 삭제 대상에서 제외되는 보존 경계 시각
     * @param pageable 조회할 최대 건수와 페이지 정보
     * @return 검색 시각과 식별자 오름차순으로 정렬된 삭제 대상 식별자
     */
    @Query("""
            select session.id
            from FoodSearchSession session
            where session.searchedAt < :cutoff
            order by session.searchedAt, session.id
            """)
    List<UUID> findRetentionIds(
            @Param("cutoff") Instant cutoff,
            Pageable pageable
    );

    /**
     * 보존 만료 기준보다 오래된 검색 세션 수를 조회한다.
     *
     * @param cutoff 보존 만료 기준 시각
     * @return 삭제 대상 검색 세션 수
     */
    long countBySearchedAtLessThan(Instant cutoff);

    /**
     * 회원의 조회 시작 시각 이후 검색 세션을 시간순으로 반환한다.
     *
     * @param memberId 회원 식별자
     * @param searchedAt 조회 시작 시각
     * @return 집계 대상 검색 세션
     */
    @Query("""
            select session
            from FoodSearchSession session
            where session.memberId = :memberId
              and session.searchedAt >= :searchedAt
            order by session.searchedAt asc, session.id asc
            """)
    List<FoodSearchSession> findAggregationTargets(
            @Param("memberId") UUID memberId,
            @Param("searchedAt") Instant searchedAt
    );

    /**
     * 조회 시작 시각 이후 검색 이력이 있는 고유 회원 수를 조회한다.
     *
     * @param searchedAt 조회 시작 시각
     * @param policyVersion 현재 동의 정책 버전
     * @return 집계 대상 회원 수
     */
    @Query("""
            select count(distinct session.memberId)
            from FoodSearchSession session
            where session.searchedAt >= :searchedAt
              and exists (
                  select consent.memberId
                  from MemberHistoryUsageConsentView consent
                  where consent.memberId = session.memberId
                    and consent.state = 'CONSENTED'
                    and consent.policyVersion = :policyVersion
              )
            """)
    long countAggregationTargetMembers(
            @Param("searchedAt") Instant searchedAt,
            @Param("policyVersion") String policyVersion
    );
}
