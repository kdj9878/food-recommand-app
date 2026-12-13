package com.recommendfood.backend.searchhistory.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.lenient;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.recommendfood.common.domain.searchhistory.FoodSearchSession;
import com.recommendfood.backend.searchhistory.internal.repository.FoodSearchSessionRepository;
import com.recommendfood.backend.member.HistoryUsageConsentReader;

@ExtendWith(MockitoExtension.class)
class FoodSearchHistoryServiceTest {

    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID EXISTING_SESSION_ID =
            UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final Instant NOW = Instant.parse("2026-07-25T12:00:00Z");
    private static final Duration TTL = Duration.ofMinutes(5);

    @Mock
    FoodSearchSessionRepository repository;

    @Mock
    FoodSearchDuplicateCache duplicateCache;

    @Mock
    HistoryUsageConsentReader consentReader;

    @Mock
    HistoryUsageConsentMetrics consentMetrics;

    FoodSearchHistoryService service;

    @BeforeEach
    void setUp() {
        service = new FoodSearchHistoryService(
                repository,
                duplicateCache,
                new FoodSearchHistoryProperties(TTL),
                Clock.fixed(NOW, ZoneOffset.UTC),
                consentReader,
                consentMetrics
        );
        lenient().when(consentReader.hasConsentForUpdate(MEMBER_ID)).thenReturn(true);
        TransactionSynchronizationManager.initSynchronization();
    }

    @DisplayName("미동의 회원의 확정 검색은 Redis와 DB에 접근하지 않는다")
    @Test
    void doesNotRecordSearchWithoutConsent() {
        given(consentReader.hasConsentForUpdate(MEMBER_ID)).willReturn(false);

        FoodSearchRecordResult result = service.record(MEMBER_ID, command());

        assertThat(result.recorded()).isFalse();
        assertThat(result.searchSessionId()).isNull();
        assertThat(result.searchedAt()).isNull();
        verify(duplicateCache, never()).reserve(any(), any(), any(), any(), any());
        verify(repository, never()).save(any());
        verify(consentMetrics).recordBlockedEvent(
                HistoryUsageConsentMetrics.BlockedEventType.FOOD_SEARCH
        );
    }

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @DisplayName("Redis 예약을 획득하면 신규 검색 세션을 한 번 저장한다")
    @Test
    void savesNewSessionAfterReservation() {
        given(duplicateCache.reserve(eq(MEMBER_ID), any(), any(), eq(NOW), eq(TTL)))
                .willAnswer(invocation -> new FoodSearchDuplicateReservation(
                        invocation.getArgument(2),
                        NOW,
                        "P|candidate|" + NOW.toEpochMilli(),
                        true
                ));

        FoodSearchRecordResult result = service.record(MEMBER_ID, command());

        assertThat(result.duplicate()).isFalse();
        assertThat(result.searchedAt()).isEqualTo(NOW);
        ArgumentCaptor<FoodSearchSession> sessionCaptor =
                ArgumentCaptor.forClass(FoodSearchSession.class);
        verify(repository).save(sessionCaptor.capture());
        assertThat(sessionCaptor.getValue().getId()).isEqualTo(result.searchSessionId());
        assertThat(sessionCaptor.getValue().getConditionFingerprint()).hasSize(64);
    }

    @Test
    void persistsJapaneseLocaleAndSeparatesDuplicateKeysFromKorean() {
        given(duplicateCache.reserve(eq(MEMBER_ID), any(), any(), eq(NOW), eq(TTL)))
                .willAnswer(invocation -> new FoodSearchDuplicateReservation(
                        invocation.getArgument(2), NOW, "P|candidate|" + NOW.toEpochMilli(), true));
        service.record(MEMBER_ID, new FoodSearchRecordCommand("ＲＡＭＥＮ", Set.of(), Set.of(), Set.of(), 1,
                com.recommendfood.common.localization.ContentLanguage.JAPANESE));
        service.record(MEMBER_ID, new FoodSearchRecordCommand("ＲＡＭＥＮ", Set.of(), Set.of(), Set.of(), 1));
        var sessions = ArgumentCaptor.forClass(FoodSearchSession.class);
        verify(repository, org.mockito.Mockito.times(2)).save(sessions.capture());
        var ja = sessions.getAllValues().get(0);
        var ko = sessions.getAllValues().get(1);
        assertThat(ja.getQueryLocale()).isEqualTo("ja");
        assertThat(ja.getNormalizedQuery()).isEqualTo("ramen");
        assertThat(ko.getQueryLocale()).isEqualTo("ko");
        assertThat(ja.getConditionFingerprint()).isNotEqualTo(ko.getConditionFingerprint());
        var fingerprints = ArgumentCaptor.forClass(String.class);
        verify(duplicateCache, org.mockito.Mockito.times(2)).reserve(eq(MEMBER_ID), fingerprints.capture(), any(), eq(NOW), eq(TTL));
        assertThat(fingerprints.getAllValues()).containsExactly(ja.getConditionFingerprint(), ko.getConditionFingerprint());
    }

    @DisplayName("DB 커밋 뒤 Redis 예약을 확정한다")
    @Test
    void commitsReservationAfterDatabaseCommit() {
        FoodSearchDuplicateReservation reservation = ownerReservation();
        given(duplicateCache.reserve(eq(MEMBER_ID), any(), any(), eq(NOW), eq(TTL)))
                .willReturn(reservation);

        service.record(MEMBER_ID, command());
        TransactionSynchronization synchronization =
                TransactionSynchronizationManager.getSynchronizations().getFirst();
        synchronization.afterCommit();
        synchronization.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);

        verify(duplicateCache).commit(eq(MEMBER_ID), any(), eq(reservation), eq(TTL));
        verify(duplicateCache, never()).release(any(), any(), any());
    }

    @DisplayName("DB 커밋 뒤 Redis 예약 확정이 실패해도 예외를 전파하지 않는다")
    @Test
    void ignoresRedisFailureAfterDatabaseCommit() {
        FoodSearchDuplicateReservation reservation = ownerReservation();
        given(duplicateCache.reserve(eq(MEMBER_ID), any(), any(), eq(NOW), eq(TTL)))
                .willReturn(reservation);
        willThrow(new IllegalStateException("redis unavailable"))
                .given(duplicateCache)
                .commit(eq(MEMBER_ID), any(), eq(reservation), eq(TTL));

        service.record(MEMBER_ID, command());
        TransactionSynchronization synchronization =
                TransactionSynchronizationManager.getSynchronizations().getFirst();

        assertThatCode(synchronization::afterCommit)
                .doesNotThrowAnyException();
        verify(duplicateCache).commit(eq(MEMBER_ID), any(), eq(reservation), eq(TTL));
    }

    @DisplayName("DB 트랜잭션이 롤백되면 Redis 예약을 해제한다")
    @Test
    void releasesReservationAfterDatabaseRollback() {
        FoodSearchDuplicateReservation reservation = ownerReservation();
        given(duplicateCache.reserve(eq(MEMBER_ID), any(), any(), eq(NOW), eq(TTL)))
                .willReturn(reservation);

        service.record(MEMBER_ID, command());
        TransactionSynchronization synchronization =
                TransactionSynchronizationManager.getSynchronizations().getFirst();
        synchronization.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);

        verify(duplicateCache).release(eq(MEMBER_ID), any(), eq(reservation));
        verify(duplicateCache, never()).commit(any(), any(), any(), any());
    }

    @DisplayName("DB 롤백 뒤 Redis 예약 해제가 실패해도 예외를 전파하지 않는다")
    @Test
    void ignoresRedisFailureAfterDatabaseRollback() {
        FoodSearchDuplicateReservation reservation = ownerReservation();
        given(duplicateCache.reserve(eq(MEMBER_ID), any(), any(), eq(NOW), eq(TTL)))
                .willReturn(reservation);
        willThrow(new IllegalStateException("redis unavailable"))
                .given(duplicateCache)
                .release(eq(MEMBER_ID), any(), eq(reservation));

        service.record(MEMBER_ID, command());
        TransactionSynchronization synchronization =
                TransactionSynchronizationManager.getSynchronizations().getFirst();

        assertThatCode(() -> synchronization.afterCompletion(
                TransactionSynchronization.STATUS_ROLLED_BACK
        )).doesNotThrowAnyException();
        verify(duplicateCache).release(eq(MEMBER_ID), any(), eq(reservation));
    }

    @DisplayName("Redis에 동일 검색이 있으면 DB에 접근하지 않고 기존 세션을 반환한다")
    @Test
    void returnsDuplicateWithoutDatabaseAccess() {
        Instant existingAt = NOW.minusSeconds(30);
        given(duplicateCache.reserve(eq(MEMBER_ID), any(), any(), eq(NOW), eq(TTL)))
                .willReturn(new FoodSearchDuplicateReservation(
                        EXISTING_SESSION_ID,
                        existingAt,
                        "C|" + EXISTING_SESSION_ID + "|" + existingAt.toEpochMilli(),
                        false
                ));

        FoodSearchRecordResult result = service.record(MEMBER_ID, command());

        assertThat(result.searchSessionId()).isEqualTo(EXISTING_SESSION_ID);
        assertThat(result.duplicate()).isTrue();
        assertThat(result.searchedAt()).isEqualTo(existingAt);
        verify(repository, never()).save(any());
    }

    @DisplayName("Redis 장애 시 중복 조회 없이 신규 세션을 DB에 한 번 저장한다")
    @Test
    void fallsBackToDatabaseInsertWhenRedisFails() {
        given(duplicateCache.reserve(eq(MEMBER_ID), any(), any(), eq(NOW), eq(TTL)))
                .willThrow(new IllegalStateException("redis unavailable"));

        FoodSearchRecordResult result = service.record(MEMBER_ID, command());

        assertThat(result.duplicate()).isFalse();
        verify(repository).save(any(FoodSearchSession.class));
    }

    private FoodSearchRecordCommand command() {
        return new FoodSearchRecordCommand(
                "라멘",
                Set.of("JP"),
                Set.of("NOODLE"),
                Set.of("HOT"),
                5
        );
    }

    private FoodSearchDuplicateReservation ownerReservation() {
        return new FoodSearchDuplicateReservation(
                EXISTING_SESSION_ID,
                NOW,
                "P|" + EXISTING_SESSION_ID + "|" + NOW.toEpochMilli(),
                true
        );
    }
}
