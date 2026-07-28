package com.recommendfood.backend.searchhistory.internal.repository;

import java.util.UUID;

import org.springframework.stereotype.Repository;

import jakarta.persistence.EntityManager;

/**
 * 회원 탈퇴 시 검색 이력과 개인화 데이터를 일괄 삭제한다.
 */
@Repository
public class FoodSearchHistoryDeletionRepository {

    private final EntityManager entityManager;

    public FoodSearchHistoryDeletionRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    public int deleteRecommendationEvents(UUID memberId) {
        return entityManager.createQuery("""
                delete from FoodRecommendationExposureEvent event
                where event.memberId = :memberId
                """)
                .setParameter("memberId", memberId)
                .executeUpdate();
    }

    public int deleteSelectionEvents(UUID memberId) {
        return entityManager.createQuery("""
                delete from FoodSelectionEvent event
                where event.memberId = :memberId
                """)
                .setParameter("memberId", memberId)
                .executeUpdate();
    }

    public int deletePreferences(UUID memberId) {
        return entityManager.createQuery("""
                delete from FoodSearchPreferenceAggregate aggregate
                where aggregate.memberId = :memberId
                """)
                .setParameter("memberId", memberId)
                .executeUpdate();
    }

    public int deleteSessions(UUID memberId) {
        return entityManager.createQuery("""
                delete from FoodSearchSession session
                where session.memberId = :memberId
                """)
                .setParameter("memberId", memberId)
                .executeUpdate();
    }
}
