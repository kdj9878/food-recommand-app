package com.recommendfood.backend.searchhistory.internal.repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.recommendfood.backend.searchhistory.internal.domain.FoodSearchSession;

/**
 * 음식 검색 세션의 영속화를 담당하는 저장소이다.
 */
public interface FoodSearchSessionRepository extends JpaRepository<FoodSearchSession, UUID> {

    /**
     * 회원의 점수 집계 대상 검색 세션을 오래된 검색부터 조회한다.
     *
     * @param memberId 집계 대상 회원 식별자
     * @param searchedAt 검색 이력 조회 시작 시각
     * @return 조회 시작 시각 이후의 검색 세션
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
}
