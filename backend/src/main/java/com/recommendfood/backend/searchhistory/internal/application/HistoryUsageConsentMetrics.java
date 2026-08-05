package com.recommendfood.backend.searchhistory.internal.application;

import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * 이력 활용 동의로 차단된 이벤트와 철회 데이터 정리 결과를 집계한다.
 *
 * <p>태그는 고정된 이벤트 유형과 처리 결과만 사용하며 회원 ID를 포함하지 않는다.</p>
 */
@Component
public class HistoryUsageConsentMetrics {

    private static final String BLOCKED_EVENT_METRIC =
            "recommend.food.history.consent.blocked.events";
    private static final String WITHDRAWAL_CLEANUP_METRIC =
            "recommend.food.history.consent.withdrawal.cleanup";

    private final MeterRegistry registry;

    /**
     * 동의 기반 이력 처리 지표 저장소를 초기화한다.
     *
     * @param registry 애플리케이션 지표 저장소
     */
    public HistoryUsageConsentMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    /**
     * 미동의로 저장하지 않은 행동 이벤트를 기록한다.
     *
     * @param eventType 값의 종류가 제한된 행동 이벤트 유형
     */
    public void recordBlockedEvent(BlockedEventType eventType) {
        Counter.builder(BLOCKED_EVENT_METRIC)
                .description("이력 활용 미동의로 저장하지 않은 행동 이벤트 수")
                .tag("event_type", eventType.metricValue())
                .register(registry)
                .increment();
    }

    /** 철회 후 회원 데이터 정리 성공을 기록한다. */
    public void recordWithdrawalCleanupSuccess() {
        recordWithdrawalCleanup("success");
    }

    /** 철회 후 회원 데이터 정리 실패를 기록한다. */
    public void recordWithdrawalCleanupFailure() {
        recordWithdrawalCleanup("failure");
    }

    /**
     * 철회 데이터 정리 결과 카운터를 증가시킨다.
     *
     * @param result 성공 또는 실패 결과
     */
    private void recordWithdrawalCleanup(String result) {
        Counter.builder(WITHDRAWAL_CLEANUP_METRIC)
                .description("이력 활용 동의 철회 후 회원 데이터 정리 결과 수")
                .tag("result", result)
                .register(registry)
                .increment();
    }

    /** 미동의 차단 지표에서 허용하는 행동 이벤트 유형 */
    public enum BlockedEventType {
        /** 확정 검색 이력 */
        FOOD_SEARCH("food_search"),
        /** 검색 결과 음식 선택 */
        SEARCH_RESULT_SELECTION("search_result_selection"),
        /** 추천 음식 목록 노출 */
        RECOMMENDATION_EXPOSURE("recommendation_exposure"),
        /** 추천 음식 선택 */
        RECOMMENDATION_SELECTION("recommendation_selection");

        private final String metricValue;

        BlockedEventType(String metricValue) {
            this.metricValue = metricValue;
        }

        /**
         * Prometheus 태그에 사용할 고정 문자열을 반환한다.
         *
         * @return 이벤트 유형 태그 값
         */
        public String metricValue() {
            return metricValue;
        }
    }
}
