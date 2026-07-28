package com.recommendfood.backend.searchhistory.internal.repository;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.recommendfood.common.domain.searchhistory.FoodSelectionEvent;

/**
 * 음식 선택 원본 이벤트의 저장과 멱등 조회를 담당한다.
 */
public interface FoodSelectionEventRepository
        extends JpaRepository<FoodSelectionEvent, UUID> {

    /**
     * 회원과 클라이언트 이벤트 ID로 저장된 선택 이벤트를 조회한다.
     *
     * @param memberId 회원 식별자
     * @param eventId 클라이언트 이벤트 식별자
     * @return 저장된 이벤트
     */
    Optional<FoodSelectionEvent> findByMemberIdAndEventId(UUID memberId, UUID eventId);

    /**
     * 회원의 후보 음식별 마지막 선택 시각을 한 번에 조회한다.
     *
     * @param memberId 회원 식별자
     * @param foodIds 추천 후보 음식 식별자 집합
     * @return 선택 이력이 존재하는 후보별 마지막 선택 시각
     */
    @Query("""
            select event.foodId as foodId, max(event.occurredAt) as lastSelectedAt
            from FoodSelectionEvent event
            where event.memberId = :memberId
              and event.foodId in :foodIds
            group by event.foodId
            """)
    List<FoodRecentSelectionProjection> findLatestSelections(
            @Param("memberId") UUID memberId,
            @Param("foodIds") Set<Long> foodIds
    );
}
