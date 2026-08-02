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

    /**
     * 기준 시각보다 오래된 음식 선택 이벤트 식별자를 오래된 순서로 조회한다.
     *
     * @param cutoff 삭제 대상에서 제외되는 보존 경계 시각
     * @param pageable 조회할 최대 건수와 페이지 정보
     * @return 발생 시각과 식별자 오름차순으로 정렬된 삭제 대상 식별자
     */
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

    /**
     * 회원의 기준 시각 이후 음식 선택 이벤트를 발생 시각순으로 조회한다.
     *
     * @param memberId 회원 식별자
     * @param occurredAt 조회에 포함되는 발생 시작 시각
     * @return 발생 시각과 식별자 오름차순으로 정렬된 선택 이벤트
     */
    List<FoodSelectionEvent>
            findAllByMemberIdAndOccurredAtGreaterThanEqualOrderByOccurredAtAscIdAsc(
                    UUID memberId,
                    Instant occurredAt
            );
}
