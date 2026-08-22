package com.recommendfood.backend.searchhistory.internal.application;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.recommendfood.backend.member.HistoryUsageConsentWithdrawnEvent;
import com.recommendfood.backend.searchhistory.internal.repository.FoodSearchHistoryDeletionRepository;

class FoodSearchHistoryConsentWithdrawalServiceTest {

    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final HistoryUsageConsentWithdrawnEvent EVENT =
            new HistoryUsageConsentWithdrawnEvent(
                    MEMBER_ID,
                    Instant.parse("2026-08-03T00:00:00Z")
            );
    private final HistoryUsageConsentMetrics consentMetrics =
            mock(HistoryUsageConsentMetrics.class);

    @DisplayName("철회 회원의 원본과 집계를 참조 순서로 삭제하고 캐시를 무효화한다")
    @Test
    void deletesPersonalDataAndEvictsCaches() {
        FoodSearchHistoryDeletionRepository repository =
                mock(FoodSearchHistoryDeletionRepository.class);
        FoodSearchPreferenceCache preferenceCache =
                mock(FoodSearchPreferenceCache.class);
        FoodSearchDuplicateCache duplicateCache =
                mock(FoodSearchDuplicateCache.class);
        var service = service(repository, preferenceCache, duplicateCache);

        service.deleteWithdrawnMemberData(EVENT);

        InOrder deletionOrder = inOrder(repository);
        deletionOrder.verify(repository).deleteRecommendationEvents(MEMBER_ID);
        deletionOrder.verify(repository).deleteSelectionEvents(MEMBER_ID);
        deletionOrder.verify(repository).deletePreferences(MEMBER_ID);
        deletionOrder.verify(repository).deleteSessions(MEMBER_ID);
        verify(preferenceCache).evictMember(MEMBER_ID);
        verify(duplicateCache).evictMember(MEMBER_ID);
        verify(consentMetrics).recordWithdrawalCleanupSuccess();
    }

    @DisplayName("이미 삭제된 회원의 철회 이벤트를 다시 처리해도 성공한다")
    @Test
    void repeatedCleanupIsIdempotent() {
        FoodSearchHistoryDeletionRepository repository =
                mock(FoodSearchHistoryDeletionRepository.class);
        FoodSearchPreferenceCache preferenceCache =
                mock(FoodSearchPreferenceCache.class);
        FoodSearchDuplicateCache duplicateCache =
                mock(FoodSearchDuplicateCache.class);
        when(repository.deleteRecommendationEvents(MEMBER_ID)).thenReturn(0);
        when(repository.deleteSelectionEvents(MEMBER_ID)).thenReturn(0);
        when(repository.deletePreferences(MEMBER_ID)).thenReturn(0);
        when(repository.deleteSessions(MEMBER_ID)).thenReturn(0);
        var service = service(repository, preferenceCache, duplicateCache);

        assertThatCode(() -> {
            service.deleteWithdrawnMemberData(EVENT);
            service.deleteWithdrawnMemberData(EVENT);
        }).doesNotThrowAnyException();

        verify(repository, times(2)).deleteRecommendationEvents(MEMBER_ID);
        verify(repository, times(2)).deleteSelectionEvents(MEMBER_ID);
        verify(repository, times(2)).deletePreferences(MEMBER_ID);
        verify(repository, times(2)).deleteSessions(MEMBER_ID);
        verify(preferenceCache, times(2)).evictMember(MEMBER_ID);
        verify(duplicateCache, times(2)).evictMember(MEMBER_ID);
    }

    @DisplayName("캐시 무효화 실패를 전파하고 같은 이벤트로 전체 정리를 재시도할 수 있다")
    @Test
    void failedCleanupCanBeRetried() {
        FoodSearchHistoryDeletionRepository repository =
                mock(FoodSearchHistoryDeletionRepository.class);
        FoodSearchPreferenceCache preferenceCache =
                mock(FoodSearchPreferenceCache.class);
        FoodSearchDuplicateCache duplicateCache =
                mock(FoodSearchDuplicateCache.class);
        doThrow(new IllegalStateException("redis unavailable"))
                .doNothing()
                .when(preferenceCache)
                .evictMember(MEMBER_ID);
        var service = service(repository, preferenceCache, duplicateCache);

        assertThatThrownBy(() -> service.deleteWithdrawnMemberData(EVENT))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("redis unavailable");
        verify(consentMetrics).recordWithdrawalCleanupFailure();
        assertThatCode(() -> service.deleteWithdrawnMemberData(EVENT))
                .doesNotThrowAnyException();

        verify(repository, times(2)).deleteRecommendationEvents(MEMBER_ID);
        verify(repository, times(2)).deleteSelectionEvents(MEMBER_ID);
        verify(repository, times(2)).deletePreferences(MEMBER_ID);
        verify(repository, times(2)).deleteSessions(MEMBER_ID);
        verify(preferenceCache, times(2)).evictMember(MEMBER_ID);
        verify(duplicateCache).evictMember(MEMBER_ID);
    }

    @DisplayName("철회 데이터 정리 성공은 트랜잭션 커밋 후 기록한다")
    @Test
    void recordsCleanupSuccessAfterTransactionCommit() {
        FoodSearchHistoryDeletionRepository repository =
                mock(FoodSearchHistoryDeletionRepository.class);
        FoodSearchPreferenceCache preferenceCache =
                mock(FoodSearchPreferenceCache.class);
        FoodSearchDuplicateCache duplicateCache =
                mock(FoodSearchDuplicateCache.class);
        var service = service(repository, preferenceCache, duplicateCache);
        TransactionSynchronizationManager.initSynchronization();
        try {
            service.deleteWithdrawnMemberData(EVENT);

            verify(consentMetrics, never()).recordWithdrawalCleanupSuccess();
            TransactionSynchronizationManager.getSynchronizations().forEach(
                    synchronization -> synchronization.afterCompletion(
                            TransactionSynchronization.STATUS_COMMITTED
                    )
            );

            verify(consentMetrics).recordWithdrawalCleanupSuccess();
            verify(consentMetrics, never()).recordWithdrawalCleanupFailure();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private FoodSearchHistoryConsentWithdrawalService service(
            FoodSearchHistoryDeletionRepository repository,
            FoodSearchPreferenceCache preferenceCache,
            FoodSearchDuplicateCache duplicateCache
    ) {
        return new FoodSearchHistoryConsentWithdrawalService(
                repository,
                preferenceCache,
                duplicateCache,
                consentMetrics
        );
    }
}
