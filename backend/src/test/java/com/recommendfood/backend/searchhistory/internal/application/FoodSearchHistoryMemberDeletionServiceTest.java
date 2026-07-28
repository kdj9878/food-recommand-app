package com.recommendfood.backend.searchhistory.internal.application;

import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import com.recommendfood.backend.member.MemberDeletedEvent;
import com.recommendfood.backend.searchhistory.internal.repository.FoodSearchHistoryDeletionRepository;

class FoodSearchHistoryMemberDeletionServiceTest {

    private static final UUID MEMBER_ID =
            UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Test
    void deletesMemberDataInDependencyOrderAndEvictsCaches() {
        FoodSearchHistoryDeletionRepository repository =
                mock(FoodSearchHistoryDeletionRepository.class);
        FoodSearchPreferenceCache preferenceCache =
                mock(FoodSearchPreferenceCache.class);
        FoodSearchDuplicateCache duplicateCache =
                mock(FoodSearchDuplicateCache.class);
        var service = new FoodSearchHistoryMemberDeletionService(
                repository,
                preferenceCache,
                duplicateCache
        );

        service.deleteMemberData(new MemberDeletedEvent(MEMBER_ID));

        InOrder order = inOrder(repository);
        order.verify(repository).deleteRecommendationEvents(MEMBER_ID);
        order.verify(repository).deleteSelectionEvents(MEMBER_ID);
        order.verify(repository).deletePreferences(MEMBER_ID);
        order.verify(repository).deleteSessions(MEMBER_ID);
        verify(preferenceCache).evictMember(MEMBER_ID);
        verify(duplicateCache).evictMember(MEMBER_ID);
    }

    @Test
    void cacheFailureDoesNotCancelDatabaseDeletion() {
        FoodSearchHistoryDeletionRepository repository =
                mock(FoodSearchHistoryDeletionRepository.class);
        FoodSearchPreferenceCache preferenceCache =
                mock(FoodSearchPreferenceCache.class);
        FoodSearchDuplicateCache duplicateCache =
                mock(FoodSearchDuplicateCache.class);
        doThrow(new IllegalStateException())
                .when(preferenceCache)
                .evictMember(MEMBER_ID);
        var service = new FoodSearchHistoryMemberDeletionService(
                repository,
                preferenceCache,
                duplicateCache
        );

        service.deleteMemberData(new MemberDeletedEvent(MEMBER_ID));

        verify(repository).deleteSessions(MEMBER_ID);
        verify(duplicateCache).evictMember(MEMBER_ID);
    }
}
