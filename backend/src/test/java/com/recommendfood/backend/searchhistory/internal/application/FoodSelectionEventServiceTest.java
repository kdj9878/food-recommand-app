package com.recommendfood.backend.searchhistory.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.lenient;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import com.recommendfood.backend.searchhistory.internal.repository.FoodSearchSessionRepository;
import com.recommendfood.backend.searchhistory.internal.repository.FoodSelectionEventRepository;
import com.recommendfood.common.domain.searchhistory.FoodSearchSession;
import com.recommendfood.common.domain.searchhistory.FoodSelectionEvent;
import com.recommendfood.backend.member.HistoryUsageConsentReader;

@ExtendWith(MockitoExtension.class)
class FoodSelectionEventServiceTest {

    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID EVENT_ID =
            UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID SESSION_ID =
            UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final Instant NOW = Instant.parse("2026-07-27T12:00:00Z");
    private static final FoodSelectionRecordCommand COMMAND =
            new FoodSelectionRecordCommand(EVENT_ID, 10L, 2);

    @Mock
    FoodSelectionEventRepository eventRepository;

    @Mock
    FoodSearchSessionRepository sessionRepository;

    @Mock
    FoodSelectionEventPersistence persistence;

    @Mock
    FoodSearchSession session;

    @Mock
    HistoryUsageConsentReader consentReader;

    @Mock
    HistoryUsageConsentMetrics consentMetrics;

    @Mock
    PlatformTransactionManager transactionManager;

    FoodSelectionEventService service;

    @BeforeEach
    void setUp() {
        service = new FoodSelectionEventService(
                eventRepository,
                sessionRepository,
                persistence,
                Clock.fixed(NOW, ZoneOffset.UTC),
                consentReader,
                consentMetrics,
                transactionManager
        );
        given(transactionManager.getTransaction(org.mockito.ArgumentMatchers.any()))
                .willAnswer(invocation -> new SimpleTransactionStatus());
        lenient().when(consentReader.hasConsentForUpdate(MEMBER_ID)).thenReturn(true);
    }

    @DisplayName("미동의 회원의 검색 선택은 저장소와 검색 세션을 조회하지 않는다")
    @Test
    void doesNotRecordSelectionWithoutConsent() {
        given(consentReader.hasConsentForUpdate(MEMBER_ID)).willReturn(false);

        FoodSelectionRecordResult result = service.record(MEMBER_ID, SESSION_ID, COMMAND);

        assertThat(result.recorded()).isFalse();
        assertThat(result.eventId()).isEqualTo(EVENT_ID);
        verify(consentMetrics).recordBlockedEvent(
                HistoryUsageConsentMetrics.BlockedEventType.SEARCH_RESULT_SELECTION
        );
        assertThat(result.occurredAt()).isNull();
        verify(eventRepository, never()).findByMemberIdAndEventId(MEMBER_ID, EVENT_ID);
        verify(sessionRepository, never()).findByIdAndMemberId(SESSION_ID, MEMBER_ID);
        verify(persistence, never()).save(
                org.mockito.ArgumentMatchers.<FoodSelectionEvent>any());
    }

    @DisplayName("소유한 검색 세션의 음식 선택을 서버 시각으로 저장한다")
    @Test
    void recordsSelection() {
        given(eventRepository.findByMemberIdAndEventId(MEMBER_ID, EVENT_ID))
                .willReturn(Optional.empty());
        given(sessionRepository.findByIdAndMemberId(SESSION_ID, MEMBER_ID))
                .willReturn(Optional.of(session));
        given(persistence.save(
                org.mockito.ArgumentMatchers.<FoodSelectionEvent>any()))
                .willAnswer(invocation -> invocation.<FoodSelectionEvent>getArgument(0));

        FoodSelectionRecordResult result = service.record(MEMBER_ID, SESSION_ID, COMMAND);

        assertThat(result.eventId()).isEqualTo(EVENT_ID);
        assertThat(result.duplicate()).isFalse();
        assertThat(result.occurredAt()).isEqualTo(NOW);
        verify(persistence).save(org.mockito.ArgumentMatchers
                .<FoodSelectionEvent>argThat(event ->
                event.getMemberId().equals(MEMBER_ID)
                        && event.getSearchSessionId().equals(SESSION_ID)
                        && event.getFoodId() == 10L
                        && event.getPosition() == 2
                        && event.getOccurredAt().equals(NOW)
        ));
    }

    @DisplayName("같은 이벤트 ID와 payload의 재요청은 저장 없이 최초 결과를 반환한다")
    @Test
    void returnsExistingSelectionForIdempotentRetry() {
        FoodSelectionEvent existing = event(SESSION_ID, 10L, 2);
        given(eventRepository.findByMemberIdAndEventId(MEMBER_ID, EVENT_ID))
                .willReturn(Optional.of(existing));

        FoodSelectionRecordResult result = service.record(MEMBER_ID, SESSION_ID, COMMAND);

        assertThat(result.eventId()).isEqualTo(EVENT_ID);
        assertThat(result.duplicate()).isTrue();
        assertThat(result.occurredAt()).isEqualTo(NOW);
        verify(sessionRepository, never()).findByIdAndMemberId(SESSION_ID, MEMBER_ID);
        verify(persistence, never()).save(
                org.mockito.ArgumentMatchers.<FoodSelectionEvent>any());
    }

    @DisplayName("같은 이벤트 ID를 다른 payload에 재사용하면 거부한다")
    @Test
    void rejectsReusedEventIdWithDifferentPayload() {
        given(eventRepository.findByMemberIdAndEventId(MEMBER_ID, EVENT_ID))
                .willReturn(Optional.of(event(SESSION_ID, 11L, 2)));

        assertThatThrownBy(() -> service.record(MEMBER_ID, SESSION_ID, COMMAND))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("같은 이벤트 ID가 다른 음식 선택 요청에 사용되었습니다.");
    }

    @DisplayName("회원이 소유하지 않은 검색 세션의 선택을 거부한다")
    @Test
    void rejectsSelectionForUnknownSession() {
        given(eventRepository.findByMemberIdAndEventId(MEMBER_ID, EVENT_ID))
                .willReturn(Optional.empty());
        given(sessionRepository.findByIdAndMemberId(SESSION_ID, MEMBER_ID))
                .willReturn(Optional.empty());

        assertThatThrownBy(() -> service.record(MEMBER_ID, SESSION_ID, COMMAND))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("검색 세션을 찾을 수 없습니다.");
        verify(persistence, never()).save(
                org.mockito.ArgumentMatchers.<FoodSelectionEvent>any());
    }

    @DisplayName("동시 저장 충돌 후 같은 이벤트를 찾으면 멱등 성공으로 처리한다")
    @Test
    void handlesConcurrentIdempotentRetry() {
        FoodSelectionEvent existing = event(SESSION_ID, 10L, 2);
        given(eventRepository.findByMemberIdAndEventId(MEMBER_ID, EVENT_ID))
                .willReturn(Optional.empty())
                .willReturn(Optional.of(existing));
        given(sessionRepository.findByIdAndMemberId(SESSION_ID, MEMBER_ID))
                .willReturn(Optional.of(session));
        given(persistence.save(
                org.mockito.ArgumentMatchers.<FoodSelectionEvent>any()))
                .willThrow(new DataIntegrityViolationException("duplicate"));

        FoodSelectionRecordResult result = service.record(MEMBER_ID, SESSION_ID, COMMAND);

        assertThat(result.duplicate()).isTrue();
        assertThat(result.occurredAt()).isEqualTo(NOW);
    }

    @DisplayName("저장 무결성 오류 후 같은 이벤트가 없으면 원래 오류를 전달한다")
    @Test
    void rethrowsUnrelatedIntegrityViolation() {
        DataIntegrityViolationException exception =
                new DataIntegrityViolationException("constraint");
        given(eventRepository.findByMemberIdAndEventId(MEMBER_ID, EVENT_ID))
                .willReturn(Optional.empty());
        given(sessionRepository.findByIdAndMemberId(SESSION_ID, MEMBER_ID))
                .willReturn(Optional.of(session));
        given(persistence.save(
                org.mockito.ArgumentMatchers.<FoodSelectionEvent>any()))
                .willThrow(exception);

        assertThatThrownBy(() -> service.record(MEMBER_ID, SESSION_ID, COMMAND))
                .isSameAs(exception);
    }

    @DisplayName("충돌 복구 전에 철회됐으면 기존 이벤트 조회 없이 미저장으로 반환한다")
    @Test
    void blocksRetryAfterWithdrawal() {
        given(consentReader.hasConsentForUpdate(MEMBER_ID)).willReturn(true, false);
        given(eventRepository.findByMemberIdAndEventId(MEMBER_ID, EVENT_ID)).willReturn(Optional.empty());
        given(sessionRepository.findByIdAndMemberId(SESSION_ID, MEMBER_ID)).willReturn(Optional.of(session));
        given(persistence.save(org.mockito.ArgumentMatchers.any()))
                .willThrow(new DataIntegrityViolationException("duplicate"));

        var result = service.record(MEMBER_ID, SESSION_ID, COMMAND);

        assertThat(result.recorded()).isFalse();
        verify(eventRepository).findByMemberIdAndEventId(MEMBER_ID, EVENT_ID);
        verify(consentMetrics).recordBlockedEvent(HistoryUsageConsentMetrics.BlockedEventType.SEARCH_RESULT_SELECTION);
    }

    private FoodSelectionEvent event(UUID sessionId, long foodId, int position) {
        return FoodSelectionEvent.create(
                MEMBER_ID,
                EVENT_ID,
                sessionId,
                foodId,
                position,
                NOW
        );
    }
}
