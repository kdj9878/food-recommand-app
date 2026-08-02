package com.recommendfood.batch.repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.recommendfood.common.domain.searchhistory.FoodSelectionEvent;

/**
 * 검색 결과 선택 행동을 선호도 집계에 제공하는 저장소다.
 */
public interface FoodSelectionEventBatchRepository
        extends JpaRepository<FoodSelectionEvent, UUID> {

    @Query("""
            select event.id
            from FoodSelectionEvent event
            where event.occurredAt < :cutoff
            order by event.occurredAt, event.id
            """)
    List<UUID> findRetentionIds(
            @Param("cutoff") Instant cutoff,
            Pageable pageable
    );

    /**
     * 보존 만료 기준보다 오래된 검색 선택 이벤트 수를 조회한다.
     *
     * @param cutoff 보존 만료 기준 시각
     * @return 삭제 대상 검색 선택 이벤트 수
     */
    long countByOccurredAtLessThan(Instant cutoff);

    List<FoodSelectionEvent>
            findAllByMemberIdAndOccurredAtGreaterThanEqualOrderByOccurredAtAscIdAsc(
                    UUID memberId,
                    Instant occurredAt
            );
}
