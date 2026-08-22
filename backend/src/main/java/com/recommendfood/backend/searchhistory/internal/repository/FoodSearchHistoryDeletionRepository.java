package com.recommendfood.backend.searchhistory.internal.repository;

import java.util.UUID;

import org.springframework.stereotype.Repository;

import jakarta.persistence.EntityManager;

/**
 * 회원 탈퇴 시 검색 이력과 개인화 데이터를 회원 단위로 일괄 삭제하는 저장소입니다.
 *
 * <p>각 메서드는 JPQL bulk delete를 사용하므로 개별 엔티티 조회와 생명주기 콜백을
 * 수행하지 않습니다. 호출자는 참조 무결성에 맞는 삭제 순서를 보장해야 합니다.</p>
 */
@Repository
public class FoodSearchHistoryDeletionRepository {

    private final EntityManager entityManager;

    /**
     * JPQL bulk delete를 실행할 엔티티 매니저로 저장소를 구성합니다.
     *
     * @param entityManager 현재 트랜잭션에 참여하는 엔티티 매니저
     */
    public FoodSearchHistoryDeletionRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /**
     * 회원에게 노출된 추천 후보와 추천 선택 기록을 삭제합니다.
     *
     * @param memberId 삭제할 추천 이벤트 소유 회원 식별자
     * @return 삭제된 추천 노출 이벤트 행 수
     */
    public int deleteRecommendationEvents(UUID memberId) {
        return entityManager.createQuery("""
                delete from FoodRecommendationExposureEvent event
                where event.memberId = :memberId
                """)
                .setParameter("memberId", memberId)
                .executeUpdate();
    }

    /**
     * 회원이 검색 결과에서 선택한 행동 이벤트를 삭제합니다.
     *
     * <p>검색 세션을 삭제하기 전에 호출해야 합니다.</p>
     *
     * @param memberId 삭제할 선택 이벤트 소유 회원 식별자
     * @return 삭제된 선택 이벤트 행 수
     */
    public int deleteSelectionEvents(UUID memberId) {
        return entityManager.createQuery("""
                delete from FoodSelectionEvent event
                where event.memberId = :memberId
                """)
                .setParameter("memberId", memberId)
                .executeUpdate();
    }

    /**
     * 회원의 검색 행동으로 계산된 개인화 선호도 집계를 삭제합니다.
     *
     * @param memberId 삭제할 선호도 집계 소유 회원 식별자
     * @return 삭제된 선호도 집계 행 수
     */
    public int deletePreferences(UUID memberId) {
        return entityManager.createQuery("""
                delete from FoodSearchPreferenceAggregate aggregate
                where aggregate.memberId = :memberId
                """)
                .setParameter("memberId", memberId)
                .executeUpdate();
    }

    /**
     * 회원의 음식 검색 세션을 삭제합니다.
     *
     * <p>세션을 참조하는 선택 이벤트가 먼저 삭제된 후 호출해야 합니다.</p>
     *
     * @param memberId 삭제할 검색 세션 소유 회원 식별자
     * @return 삭제된 검색 세션 행 수
     */
    public int deleteSessions(UUID memberId) {
        return entityManager.createQuery("""
                delete from FoodSearchSession session
                where session.memberId = :memberId
                """)
                .setParameter("memberId", memberId)
                .executeUpdate();
    }
}
