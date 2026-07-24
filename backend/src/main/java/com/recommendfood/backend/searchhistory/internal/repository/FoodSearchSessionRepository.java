package com.recommendfood.backend.searchhistory.internal.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.recommendfood.backend.searchhistory.internal.domain.FoodSearchSession;

/**
 * 음식 검색 세션의 저장과 최근 중복 검색 조회를 담당하는 저장소이다.
 */
public interface FoodSearchSessionRepository
        extends JpaRepository<FoodSearchSession, UUID>, FoodSearchSessionQueryRepository {
}
