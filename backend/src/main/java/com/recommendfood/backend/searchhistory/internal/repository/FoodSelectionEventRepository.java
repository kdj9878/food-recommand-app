package com.recommendfood.backend.searchhistory.internal.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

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
}
