package com.recommendfood.backend.searchhistory.internal.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.recommendfood.backend.member.HistoryUsageConsentWithdrawnEvent;
import com.recommendfood.backend.searchhistory.internal.repository.FoodSearchHistoryDeletionRepository;

/**
 * 이력 활용 동의 철회 회원의 검색 원본과 개인화 데이터를 정리하는 서비스
 *
 * <p>회원 모듈의 철회 트랜잭션에 동기식으로 참여한다. DB 삭제 또는 Redis 캐시
 * 무효화가 실패하면 예외를 전파해 철회 상태를 롤백하고 같은 요청으로 재시도할 수
 * 있게 한다.</p>
 */
@Service
public class FoodSearchHistoryConsentWithdrawalService {

    private static final Logger log = LoggerFactory.getLogger(
            FoodSearchHistoryConsentWithdrawalService.class
    );

    /** 회원별 검색 이력과 개인화 데이터를 삭제하는 저장소 */
    private final FoodSearchHistoryDeletionRepository repository;

    /** 회원별 검색 선호도 Redis 캐시 */
    private final FoodSearchPreferenceCache preferenceCache;

    /** 회원별 확정 검색 중복 방지 Redis 캐시 */
    private final FoodSearchDuplicateCache duplicateCache;

    /** 철회 데이터 정리 성공·실패 지표 기록기 */
    private final HistoryUsageConsentMetrics consentMetrics;

    /**
     * 동의 철회 데이터 정리에 필요한 저장소와 캐시를 초기화한다.
     *
     * @param repository 회원별 검색 이력과 개인화 데이터 삭제 저장소
     * @param preferenceCache 회원별 검색 선호도 캐시
     * @param duplicateCache 회원별 확정 검색 중복 방지 캐시
     * @param consentMetrics 철회 데이터 정리 결과 지표 기록기
     */
    public FoodSearchHistoryConsentWithdrawalService(
            FoodSearchHistoryDeletionRepository repository,
            FoodSearchPreferenceCache preferenceCache,
            FoodSearchDuplicateCache duplicateCache,
            HistoryUsageConsentMetrics consentMetrics
    ) {
        this.repository = repository;
        this.preferenceCache = preferenceCache;
        this.duplicateCache = duplicateCache;
        this.consentMetrics = consentMetrics;
    }

    /**
     * 철회 회원의 원본 이벤트와 선호도 집계를 삭제하고 Redis 캐시를 무효화한다.
     *
     * <p>추천 노출·선택, 검색 선택, 회원별 선호도 집계, 확정 검색 세션 순으로
     * 삭제해 참조 무결성을 지킨다. 이미 삭제된 데이터를 다시 처리해도 각 삭제 건수가
     * 0으로 끝나므로 재실행할 수 있다.</p>
     *
     * @param event 철회 회원 ID와 철회 시각을 포함한 이벤트
     */
    @EventListener
    @Transactional
    public void deleteWithdrawnMemberData(HistoryUsageConsentWithdrawnEvent event) {
        boolean synchronizedWithTransaction = synchronizeCleanupMetric();
        try {
            int recommendationEvents =
                    repository.deleteRecommendationEvents(event.memberId());
            int selectionEvents = repository.deleteSelectionEvents(event.memberId());
            int preferences = repository.deletePreferences(event.memberId());
            int sessions = repository.deleteSessions(event.memberId());
            preferenceCache.evictMember(event.memberId());
            duplicateCache.evictMember(event.memberId());
            if (!synchronizedWithTransaction) {
                consentMetrics.recordWithdrawalCleanupSuccess();
            }
            log.info(
                    "이력 활용 동의 철회 회원의 개인화 데이터를 삭제했습니다. recommendationEventCount={}, selectionEventCount={}, preferenceCount={}, sessionCount={}",
                    recommendationEvents,
                    selectionEvents,
                    preferences,
                    sessions
            );
        } catch (RuntimeException exception) {
            if (!synchronizedWithTransaction) {
                consentMetrics.recordWithdrawalCleanupFailure();
            }
            throw exception;
        }
    }

    /**
     * 실제 트랜잭션 완료 상태에 맞춰 철회 데이터 정리 결과를 기록한다.
     *
     * <p>트랜잭션 밖에서 직접 호출되는 단위 테스트와 같은 환경에서는 등록하지 않고
     * 호출자가 메서드 실행 결과를 즉시 기록한다.</p>
     *
     * @return 트랜잭션 완료 callback을 등록했으면 {@code true}
     */
    private boolean synchronizeCleanupMetric() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return false;
        }
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCompletion(int status) {
                        if (status == STATUS_COMMITTED) {
                            consentMetrics.recordWithdrawalCleanupSuccess();
                            return;
                        }
                        consentMetrics.recordWithdrawalCleanupFailure();
                    }
                }
        );
        return true;
    }
}
