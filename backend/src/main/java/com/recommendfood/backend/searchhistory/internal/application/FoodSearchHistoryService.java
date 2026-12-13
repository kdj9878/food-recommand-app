package com.recommendfood.backend.searchhistory.internal.application;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.recommendfood.common.domain.searchhistory.FoodSearchSession;
import com.recommendfood.backend.member.HistoryUsageConsentReader;
import com.recommendfood.backend.searchhistory.internal.repository.FoodSearchSessionRepository;

import lombok.extern.slf4j.Slf4j;

/**
 * 회원의 확정 검색을 Redis로 중복 판정한 뒤 신규 검색만 DB에 저장한다.
 */
@Slf4j
@Service
public class FoodSearchHistoryService {

    private final FoodSearchSessionRepository repository;
    private final FoodSearchDuplicateCache duplicateCache;
    private final FoodSearchHistoryProperties properties;
    private final Clock clock;
    private final HistoryUsageConsentReader consentReader;
    private final HistoryUsageConsentMetrics consentMetrics;

    /**
     * 확정 검색 저장 서비스를 생성한다.
     *
     * @param repository 검색 세션 저장소
     * @param duplicateCache Redis 기반 검색 중복 캐시
     * @param properties 검색 중복 TTL 설정
     * @param clock 서버 검색 시각에 사용할 시계
     * @param consentReader 회원의 현재 이력 활용 동의 조회 계약
     * @param consentMetrics 동의 기반 이벤트 차단 지표 기록기
     */
    public FoodSearchHistoryService(
            FoodSearchSessionRepository repository,
            FoodSearchDuplicateCache duplicateCache,
            FoodSearchHistoryProperties properties,
            Clock clock,
            HistoryUsageConsentReader consentReader,
            HistoryUsageConsentMetrics consentMetrics
    ) {
        this.repository = repository;
        this.duplicateCache = duplicateCache;
        this.properties = properties;
        this.clock = clock;
        this.consentReader = consentReader;
        this.consentMetrics = consentMetrics;
    }

    /**
     * 확정 검색을 저장하거나 TTL 안에 존재하는 동일 검색 세션을 반환한다.
     *
     * <p>Redis 장애 시 중복 조회를 위해 DB에 접근하지 않고 신규 세션을 한 번 저장한다.</p>
     *
     * @param memberId 검색을 확정한 회원 식별자
     * @param command 정규화 전 검색 조건과 검색 결과 개수
     * @return 신규 또는 기존 검색 세션 정보
     * @throws IllegalArgumentException 검색 조건이나 결과 개수가 유효하지 않은 경우
     */
    @Transactional
    public FoodSearchRecordResult record(UUID memberId, FoodSearchRecordCommand command) {
        Instant searchedAt = Instant.now(clock);
        UUID candidateSessionId = UUID.randomUUID();
        FoodSearchSession candidate = FoodSearchSession.create(
                candidateSessionId,
                memberId,
                command.query(),
                command.cuisineTypeCodes(),
                command.categoryCodes(),
                command.tagCodes(),
                command.resultCount(),
                searchedAt,
                command.language()
        );
        if (!consentReader.hasConsentForUpdate(memberId)) {
            consentMetrics.recordBlockedEvent(
                    HistoryUsageConsentMetrics.BlockedEventType.FOOD_SEARCH
            );
            return FoodSearchRecordResult.notRecorded();
        }

        FoodSearchDuplicateReservation reservation;
        try {
            reservation = duplicateCache.reserve(
                    memberId,
                    candidate.getConditionFingerprint(),
                    candidateSessionId,
                    searchedAt,
                    properties.duplicateTtl()
            );
        } catch (RuntimeException exception) {
            log.warn("Redis 검색 중복 확인에 실패하여 DB 삽입으로 대체합니다.", exception);
            repository.save(candidate);
            return new FoodSearchRecordResult(candidateSessionId, false, searchedAt);
        }

        if (!reservation.owner()) {
            return new FoodSearchRecordResult(
                    reservation.sessionId(),
                    true,
                    reservation.searchedAt()
            );
        }

        synchronizeCacheAfterTransaction(
                memberId,
                candidate.getConditionFingerprint(),
                reservation
        );
        repository.save(candidate);
        return new FoodSearchRecordResult(candidateSessionId, false, searchedAt);
    }

    /**
     * DB 트랜잭션 결과에 맞춰 Redis 예약을 확정하거나 해제하는 callback을 등록한다.
     *
     * <p>커밋 후 Redis 확정에 실패하더라도 이미 완료된 DB 트랜잭션과 API 처리를 되돌리지 않는다.
     * 롤백 시에는 예약 토큰의 소유권을 확인하는 Redis 구현을 통해 현재 요청의 예약만 해제한다.</p>
     *
     * @param memberId 검색을 확정한 회원 식별자
     * @param conditionFingerprint 정규화된 검색 조건의 SHA-256 지문
     * @param reservation 현재 요청이 획득한 Redis 예약
     */
    private void synchronizeCacheAfterTransaction(
            UUID memberId,
            String conditionFingerprint,
            FoodSearchDuplicateReservation reservation
    ) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    duplicateCache.commit(
                            memberId,
                            conditionFingerprint,
                            reservation,
                            properties.duplicateTtl()
                    );
                } catch (RuntimeException exception) {
                    log.warn("Redis 검색 중복 예약을 확정하지 못했습니다.", exception);
                }
            }

            @Override
            public void afterCompletion(int status) {
                if (status == TransactionSynchronization.STATUS_COMMITTED) {
                    return;
                }
                try {
                    duplicateCache.release(memberId, conditionFingerprint, reservation);
                } catch (RuntimeException exception) {
                    log.warn("Redis 검색 중복 예약을 해제하지 못했습니다.", exception);
                }
            }
        });
    }
}
