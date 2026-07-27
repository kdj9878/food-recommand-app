package com.recommendfood.backend.food.internal.application;

import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * 검색 이력 기반 개인화 추천의 처리 결과를 민감정보 없이 집계한다.
 */
@Component
public class PersonalizedFoodRecommendationMetrics {

    private static final String METRIC_NAME = "recommend.food.recommendation.requests";

    private final Counter unauthenticated;
    private final Counter success;
    private final Counter empty;
    private final Counter disabledFallback;
    private final Counter failureFallback;
    private final Counter failure;

    /**
     * 결과 유형별 개인화 추천 카운터를 등록한다.
     *
     * @param meterRegistry 애플리케이션 지표 저장소
     */
    public PersonalizedFoodRecommendationMetrics(MeterRegistry meterRegistry) {
        unauthenticated = counter(meterRegistry, "unauthenticated");
        success = counter(meterRegistry, "personalized_success");
        empty = counter(meterRegistry, "empty");
        disabledFallback = counter(meterRegistry, "disabled_fallback");
        failureFallback = counter(meterRegistry, "failure_fallback");
        failure = counter(meterRegistry, "failure");
    }

    /**
     * 인증 없이 기존 무작위 추천을 반환한 요청을 기록한다.
     */
    public void recordUnauthenticated() {
        unauthenticated.increment();
    }

    /**
     * 검색 점수 정렬이 정상 완료된 요청을 기록한다.
     */
    public void recordSuccess() {
        success.increment();
    }

    /**
     * 후보가 없어 빈 결과를 반환한 요청을 기록한다.
     */
    public void recordEmpty() {
        empty.increment();
    }

    /**
     * 기능 비활성화로 무작위 추천을 반환한 요청을 기록한다.
     */
    public void recordDisabledFallback() {
        disabledFallback.increment();
    }

    /**
     * 점수 계산 장애로 무작위 후보를 반환한 요청을 기록한다.
     */
    public void recordFailureFallback() {
        failureFallback.increment();
    }

    /**
     * fallback 없이 실패한 개인화 추천 요청을 기록한다.
     */
    public void recordFailure() {
        failure.increment();
    }

    private Counter counter(MeterRegistry meterRegistry, String result) {
        return Counter.builder(METRIC_NAME)
                .description("검색 이력 기반 개인화 추천 처리 요청 수")
                .tag("result", result)
                .register(meterRegistry);
    }
}
