package com.recommendfood.backend.searchhistory.internal.application;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import com.recommendfood.backend.searchhistory.internal.repository.FoodSearchSessionRepository;
import com.recommendfood.backend.searchhistory.internal.repository.FoodSelectionEventRepository;
import com.recommendfood.common.domain.searchhistory.FoodSelectionEvent;
import com.recommendfood.backend.member.HistoryUsageConsentReader;

import lombok.RequiredArgsConstructor;

/**
 * 인증된 회원의 확정 검색 결과 음식 선택을 멱등하게 저장한다.
 */
@Service
@RequiredArgsConstructor
public class FoodSelectionEventService {

    private final FoodSelectionEventRepository eventRepository;
    private final FoodSearchSessionRepository sessionRepository;
    private final FoodSelectionEventPersistence persistence;
    private final Clock clock;
    private final HistoryUsageConsentReader consentReader;
    private final HistoryUsageConsentMetrics consentMetrics;
    private final PlatformTransactionManager transactionManager;

    /**
     * 음식 선택 이벤트를 저장하거나 같은 멱등 요청의 최초 결과를 반환한다.
     *
     * @param memberId 선택한 회원 식별자
     * @param searchSessionId 선택이 발생한 검색 세션 식별자
     * @param command 이벤트 ID, 음식 ID와 검색 결과 위치
     * @return 신규 또는 기존 음식 선택 이벤트 정보
     * @throws IllegalArgumentException 검색 세션 소유권이 없거나 같은 이벤트 ID의
     *                                  payload가 기존 값과 다른 경우
     */
    public FoodSelectionRecordResult record(
            UUID memberId,
            UUID searchSessionId,
            FoodSelectionRecordCommand command
    ) {
        var transaction = new TransactionTemplate(transactionManager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        try {
            return transaction.execute(status -> recordInTransaction(memberId, searchSessionId, command));
        } catch (DataIntegrityViolationException exception) {
            // 실패한 저장 트랜잭션과 분리된 최신 동의·멱등 결과 확인
            return transaction.execute(status -> {
                if (!consentReader.hasConsentForUpdate(memberId)) {
                    return notRecorded(command);
                }
                var concurrent = eventRepository.findByMemberIdAndEventId(memberId, command.eventId())
                        .orElseThrow(() -> exception);
                return duplicateResult(concurrent, searchSessionId, command);
            });
        }
    }

    private FoodSelectionRecordResult recordInTransaction(
            UUID memberId, UUID searchSessionId, FoodSelectionRecordCommand command
    ) {
        if (!consentReader.hasConsentForUpdate(memberId)) {
            return notRecorded(command);
        }
        var existing = eventRepository.findByMemberIdAndEventId(memberId, command.eventId());
        if (existing.isPresent()) {
            return duplicateResult(existing.get(), searchSessionId, command);
        }
        sessionRepository.findByIdAndMemberId(searchSessionId, memberId)
                .orElseThrow(() -> new IllegalArgumentException("검색 세션을 찾을 수 없습니다."));
        var candidate = FoodSelectionEvent.create(memberId, command.eventId(), searchSessionId,
                command.foodId(), command.position(), Instant.now(clock));
        return result(persistence.save(candidate), false);
    }

    private FoodSelectionRecordResult notRecorded(FoodSelectionRecordCommand command) {
        consentMetrics.recordBlockedEvent(
                HistoryUsageConsentMetrics.BlockedEventType.SEARCH_RESULT_SELECTION
        );
        return FoodSelectionRecordResult.notRecorded(command.eventId());
    }

    private FoodSelectionRecordResult duplicateResult(
            FoodSelectionEvent event,
            UUID searchSessionId,
            FoodSelectionRecordCommand command
    ) {
        if (!event.hasSamePayload(searchSessionId, command.foodId(), command.position()
        )) {
            throw new IllegalArgumentException("같은 이벤트 ID가 다른 음식 선택 요청에 사용되었습니다.");
        }
        return result(event, true);
    }

    private FoodSelectionRecordResult result(
            FoodSelectionEvent event,
            boolean duplicate
    ) {
        return new FoodSelectionRecordResult(
                event.getEventId(),
                duplicate,
                event.getOccurredAt()
        );
    }
}
