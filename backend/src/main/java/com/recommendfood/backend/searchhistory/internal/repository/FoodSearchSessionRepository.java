package com.recommendfood.backend.searchhistory.internal.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.recommendfood.common.domain.searchhistory.FoodSearchSession;

/**
 * 음식 검색 세션의 영속화를 담당하는 저장소이다.
 */
public interface FoodSearchSessionRepository extends JpaRepository<FoodSearchSession, UUID> {

    /**
     * 회원이 소유한 검색 세션을 조회한다.
     *
     * @param id 검색 세션 식별자
     * @param memberId 회원 식별자
     * @return 회원 소유권이 일치하는 검색 세션
     */
    Optional<FoodSearchSession> findByIdAndMemberId(UUID id, UUID memberId);
}
