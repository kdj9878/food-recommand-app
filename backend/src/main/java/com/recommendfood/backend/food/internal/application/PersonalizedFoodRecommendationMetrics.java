package com.recommendfood.backend.food.internal.application;

import java.time.Duration;

import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

/**
 * 검색 이력 기반 개인화 추천의 처리 결과를 민감정보 없이 집계한다.
 */
@Component
public class PersonalizedFoodRecommendationMetrics {

    private static final String REQUEST_METRIC_NAME =
            "recommend.food.recommendation.requests";
    private static final String DURATION_METRIC_NAME =
            "recommend.food.recommendation.duration";
    private static final String CANDIDATE_METRIC_NAME =
            "recommend.food.recommendation.candidates";
    private static final String RESULT_SIZE_METRIC_NAME =
            "recommend.food.recommendation.results";

    private final MeterRegistry meterRegistry;
    private final Counter unauthenticated;
    private final Counter noConsent;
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
        this.meterRegistry = meterRegistry;
        unauthenticated = counter(meterRegistry, "common_unauthenticated");
        noConsent = counter(meterRegistry, "common_no_consent");
        success = counter(meterRegistry, "personalized_success");
        empty = counter(meterRegistry, "empty");
        disabledFallback = counter(meterRegistry, "disabled_fallback");
        failureFallback = counter(meterRegistry, "failure_fallback");
        failure = counter(meterRegistry, "failure");
    }

    /**
     * 인증 없이 기존 무작위 추천을 반환한 요청을 기록한다.
     */
    public void recordCommonUnauthenticated() {
        unauthenticated.increment();
    }

    /**
     * 이력 활용 미동의 회원에게 공통 추천을 반환한 요청을 기록한다.
     */
    public void recordCommonNoConsent() {
        noConsent.increment();
    }

    /**
     * 검색 점수 정렬이 정상 완료된 요청을 기록한다.
     *
     * @param startedAtNanos 추천 처리를 시작한 단조 시계 시각
     * @param candidateCount 평가한 후보 수
     * @param resultCount 반환한 음식 수
     */
    public void recordSuccess(long startedAtNanos, int candidateCount, int resultCount) {
        success.increment();
        recordExecution("personalized_success", startedAtNanos, candidateCount, resultCount);
    }

    /**
     * 후보가 없어 빈 결과를 반환한 요청을 기록한다.
     *
     * @param startedAtNanos 추천 처리를 시작한 단조 시계 시각
     */
    public void recordEmpty(long startedAtNanos) {
        empty.increment();
        recordExecution("empty", startedAtNanos, 0, 0);
    }

    /**
     * 기능 비활성화로 무작위 추천을 반환한 요청을 기록한다.
     *
     * @param startedAtNanos 추천 처리를 시작한 단조 시계 시각
     * @param resultCount 반환한 음식 수
     */
    public void recordDisabledFallback(long startedAtNanos, int resultCount) {
        disabledFallback.increment();
        recordExecution("disabled_fallback", startedAtNanos, 0, resultCount);
    }

    /**
     * 점수 계산 장애로 무작위 후보를 반환한 요청을 기록한다.
     *
     * @param startedAtNanos 추천 처리를 시작한 단조 시계 시각
     * @param candidateCount 평가하려던 후보 수
     * @param resultCount 반환한 음식 수
     */
    public void recordFailureFallback(
            long startedAtNanos,
            int candidateCount,
            int resultCount
    ) {
        failureFallback.increment();
        recordExecution("failure_fallback", startedAtNanos, candidateCount, resultCount);
    }

    /**
     * fallback 없이 실패한 개인화 추천 요청을 기록한다.
     *
     * @param startedAtNanos 추천 처리를 시작한 단조 시계 시각
     * @param candidateCount 평가하려던 후보 수
     */
    public void recordFailure(long startedAtNanos, int candidateCount) {
        failure.increment();
        recordExecution("failure", startedAtNanos, candidateCount, 0);
    }

    private Counter counter(MeterRegistry meterRegistry, String result) {
        return Counter.builder(REQUEST_METRIC_NAME)
                .description("검색 이력 기반 개인화 추천 처리 요청 수")
                .tag("result", result)
                .register(meterRegistry);
    }

    private void recordExecution(
            String result,
            long startedAtNanos,
            int candidateCount,
            int resultCount
    ) {
        Duration duration = Duration.ofNanos(
                Math.max(0, System.nanoTime() - startedAtNanos)
        );
        Timer.builder(DURATION_METRIC_NAME)
                .description("검색 이력 기반 개인화 추천 처리 시간")
                .tag("result", result)
                .publishPercentileHistogram()
                .register(meterRegistry)
                .record(duration);
        summary(
                CANDIDATE_METRIC_NAME,
                "개인화 추천 요청에서 평가한 후보 수",
                result
        ).record(candidateCount);
        summary(
                RESULT_SIZE_METRIC_NAME,
                "개인화 추천 요청에서 반환한 음식 수",
                result
        ).record(resultCount);
    }

    private DistributionSummary summary(String name, String description, String result) {
        return DistributionSummary.builder(name)
                .description(description)
                .tag("result", result)
                .register(meterRegistry);
    }
}
