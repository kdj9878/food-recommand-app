package com.recommendfood.batch.repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.recommendfood.common.domain.searchhistory.FoodSelectionEvent;

/**
 * 검색 결과 선택 행동을 선호도 집계에 제공하는 저장소다.
 */
public interface FoodSelectionEventBatchRepository
        extends JpaRepository<FoodSelectionEvent, UUID> {

    List<FoodSelectionEvent>
            findAllByMemberIdAndOccurredAtGreaterThanEqualOrderByOccurredAtAscIdAsc(
                    UUID memberId,
                    Instant occurredAt
            );
}
