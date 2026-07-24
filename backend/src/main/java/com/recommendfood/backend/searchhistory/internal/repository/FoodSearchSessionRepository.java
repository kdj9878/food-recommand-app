package com.recommendfood.backend.searchhistory.internal.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.recommendfood.backend.searchhistory.internal.domain.FoodSearchSession;

/**
 * 음식 검색 세션의 영속화를 담당하는 저장소이다.
 */
public interface FoodSearchSessionRepository extends JpaRepository<FoodSearchSession, UUID> {
}
