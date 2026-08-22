package com.recommendfood.backend.searchhistory.internal.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.backend.member.MemberDeletedEvent;
import com.recommendfood.backend.searchhistory.internal.repository.FoodSearchHistoryDeletionRepository;

/**
 * 회원 탈퇴 이벤트에 따라 검색 이력, 개인화 집계 및 관련 캐시를 정리하는 서비스입니다.
 *
 * <p>{@link MemberDeletedEvent}를 동기식으로 수신하여 이벤트를 발행한 회원 탈퇴
 * 트랜잭션에 참여합니다. 데이터베이스의 {@code ON DELETE RESTRICT} 참조 무결성 계약을
 * 지키기 위해 자식 데이터부터 검색 세션 순으로 삭제합니다.</p>
 *
 * <p>Redis 캐시 삭제는 데이터베이스 삭제의 성공 여부에 영향을 주지 않는 부가 작업입니다.
 * 캐시별 실패를 경고 로그로 남기고 다음 캐시 정리와 데이터베이스 트랜잭션을 계속 진행합니다.</p>
 */
@Service
public class FoodSearchHistoryMemberDeletionService {

    private static final Logger log = LoggerFactory.getLogger(
            FoodSearchHistoryMemberDeletionService.class
    );

    private final FoodSearchHistoryDeletionRepository repository;
    private final FoodSearchPreferenceCache preferenceCache;
    private final FoodSearchDuplicateCache duplicateCache;

    /**
     * 회원 검색 데이터 삭제에 필요한 저장소와 캐시를 구성합니다.
     *
     * @param repository 회원별 검색 이력과 개인화 데이터를 일괄 삭제하는 저장소
     * @param preferenceCache 회원 검색 선호도 캐시
     * @param duplicateCache 검색 이력 중복 방지 캐시
     */
    public FoodSearchHistoryMemberDeletionService(
            FoodSearchHistoryDeletionRepository repository,
            FoodSearchPreferenceCache preferenceCache,
            FoodSearchDuplicateCache duplicateCache
    ) {
        this.repository = repository;
        this.preferenceCache = preferenceCache;
        this.duplicateCache = duplicateCache;
    }

    /**
     * 탈퇴 회원이 소유한 검색 관련 데이터를 참조 관계의 자식부터 삭제합니다.
     *
     * <p>삭제 순서는 추천 노출 이벤트, 검색 결과 선택 이벤트, 검색 선호도 집계,
     * 검색 세션입니다. 데이터베이스 삭제 후 선호도 캐시와 중복 방지 캐시를 각각
     * best-effort 방식으로 제거합니다.</p>
     *
     * @param event 정리할 회원 식별자를 포함한 회원 탈퇴 이벤트
     */
    @EventListener
    @Transactional
    public void deleteMemberData(MemberDeletedEvent event) {
        int recommendationEvents =
                repository.deleteRecommendationEvents(event.memberId());
        int selectionEvents = repository.deleteSelectionEvents(event.memberId());
        int preferences = repository.deletePreferences(event.memberId());
        int sessions = repository.deleteSessions(event.memberId());
        evictCaches(event);
        log.info(
                "탈퇴 회원의 검색 개인화 데이터를 삭제했습니다. recommendationEventCount={}, selectionEventCount={}, preferenceCount={}, sessionCount={}",
                recommendationEvents,
                selectionEvents,
                preferences,
                sessions
        );
    }

    private void evictCaches(MemberDeletedEvent event) {
        try {
            preferenceCache.evictMember(event.memberId());
        } catch (RuntimeException exception) {
            log.warn("탈퇴 회원의 검색 선호도 캐시 삭제에 실패했습니다.", exception);
        }
        try {
            duplicateCache.evictMember(event.memberId());
        } catch (RuntimeException exception) {
            log.warn("탈퇴 회원의 검색 중복 캐시 삭제에 실패했습니다.", exception);
        }
    }
}
