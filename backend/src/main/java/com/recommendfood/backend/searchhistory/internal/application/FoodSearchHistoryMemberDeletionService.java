package com.recommendfood.backend.searchhistory.internal.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.backend.member.MemberDeletedEvent;
import com.recommendfood.backend.searchhistory.internal.repository.FoodSearchHistoryDeletionRepository;

/**
 * 회원 탈퇴 이벤트에 따라 검색 이력과 개인화 데이터를 삭제한다.
 */
@Service
public class FoodSearchHistoryMemberDeletionService {

    private static final Logger log = LoggerFactory.getLogger(
            FoodSearchHistoryMemberDeletionService.class
    );

    private final FoodSearchHistoryDeletionRepository repository;
    private final FoodSearchPreferenceCache preferenceCache;
    private final FoodSearchDuplicateCache duplicateCache;

    public FoodSearchHistoryMemberDeletionService(
            FoodSearchHistoryDeletionRepository repository,
            FoodSearchPreferenceCache preferenceCache,
            FoodSearchDuplicateCache duplicateCache
    ) {
        this.repository = repository;
        this.preferenceCache = preferenceCache;
        this.duplicateCache = duplicateCache;
    }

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
