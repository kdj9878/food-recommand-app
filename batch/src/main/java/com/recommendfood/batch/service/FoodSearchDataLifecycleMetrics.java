package com.recommendfood.batch.service;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

/**
 * 검색 이력 원본과 추천 품질 집계의 수명주기 처리 결과를 고정 태그로 집계한다.
 *
 * <p>회원 식별자처럼 값의 종류가 계속 증가하는 정보는 metric tag로 사용하지 않는다.</p>
 */
@Component
public class FoodSearchDataLifecycleMetrics {

    static final String DELETED_METRIC = "recommend.food.data.lifecycle.deleted";
    static final String SKIPPED_METRIC = "recommend.food.data.lifecycle.skipped";
    static final String LAST_SUCCESS_METRIC =
            "recommend.food.data.lifecycle.last.success.timestamp";
    static final String DURATION_METRIC = "recommend.food.data.lifecycle.duration";
    static final String FAILURE_METRIC = "recommend.food.data.lifecycle.failures";
    static final String CONSECUTIVE_FAILURE_METRIC =
            "recommend.food.data.lifecycle.consecutive.failures";
    static final String BACKLOG_METRIC = "recommend.food.data.lifecycle.backlog";

    private static final String HISTORY_OPERATION = "search_history_retention";
    private static final String QUALITY_OPERATION = "recommendation_quality_retention";

    private final MeterRegistry registry;
    private final Counter historySkipped;
    private final Counter historyFailures;
    private final Counter qualityFailures;
    private final AtomicLong historyLastSuccessEpochSeconds = new AtomicLong();
    private final AtomicLong qualityLastSuccessEpochSeconds = new AtomicLong();
    private final AtomicLong historyConsecutiveFailures = new AtomicLong();
    private final AtomicLong qualityConsecutiveFailures = new AtomicLong();
    private final AtomicLong exposureBacklog = new AtomicLong();
    private final AtomicLong selectionBacklog = new AtomicLong();
    private final AtomicLong sessionBacklog = new AtomicLong();
    private final AtomicLong qualityBacklog = new AtomicLong();

    /**
     * 데이터 수명주기 지표와 마지막 성공 시각 gauge를 등록한다.
     *
     * @param registry 애플리케이션 지표 저장소
     */
    public FoodSearchDataLifecycleMetrics(MeterRegistry registry) {
        this.registry = registry;
        historySkipped = counter(
                SKIPPED_METRIC,
                "집계 미완료로 검색 이력 원본 삭제를 생략한 횟수",
                HISTORY_OPERATION,
                "aggregation_incomplete"
        );
        historyFailures = failureCounter(HISTORY_OPERATION);
        qualityFailures = failureCounter(QUALITY_OPERATION);
        lastSuccessGauge(HISTORY_OPERATION, historyLastSuccessEpochSeconds);
        lastSuccessGauge(QUALITY_OPERATION, qualityLastSuccessEpochSeconds);
        consecutiveFailureGauge(HISTORY_OPERATION, historyConsecutiveFailures);
        consecutiveFailureGauge(QUALITY_OPERATION, qualityConsecutiveFailures);
        backlogGauge("recommendation_exposure_event", exposureBacklog);
        backlogGauge("food_selection_event", selectionBacklog);
        backlogGauge("food_search_session", sessionBacklog);
        backlogGauge("recommendation_quality_aggregate", qualityBacklog);
    }

    /**
     * 검색 이력 원본 삭제 성공과 유형별 삭제 건수를 기록한다.
     *
     * @param startedAtNanos 처리를 시작한 단조 시계 시각
     * @param exposureCount 삭제한 추천 노출 이벤트 수
     * @param selectionCount 삭제한 검색 선택 이벤트 수
     * @param sessionCount 삭제한 검색 세션 수
     */
    public void recordHistorySuccess(
            long startedAtNanos,
            int exposureCount,
            int selectionCount,
            int sessionCount
    ) {
        deleted("recommendation_exposure_event", exposureCount);
        deleted("food_selection_event", selectionCount);
        deleted("food_search_session", sessionCount);
        historyConsecutiveFailures.set(0);
        recordSuccess(HISTORY_OPERATION, startedAtNanos, historyLastSuccessEpochSeconds);
    }

    /**
     * 집계 미완료로 검색 이력 원본 삭제를 생략한 결과를 기록한다.
     *
     * @param startedAtNanos 처리를 시작한 단조 시계 시각
     */
    public void recordHistorySkipped(long startedAtNanos) {
        historySkipped.increment();
        duration(HISTORY_OPERATION, "skipped", startedAtNanos);
    }

    /**
     * 검색 이력 원본 보존 처리 실패를 기록한다.
     *
     * @param startedAtNanos 처리를 시작한 단조 시계 시각
     */
    public void recordHistoryFailure(long startedAtNanos) {
        historyFailures.increment();
        historyConsecutiveFailures.incrementAndGet();
        duration(HISTORY_OPERATION, "failure", startedAtNanos);
    }

    /**
     * 추천 품질 집계 삭제 성공과 삭제 건수를 기록한다.
     *
     * @param startedAtNanos 처리를 시작한 단조 시계 시각
     * @param deletedCount 삭제한 추천 품질 집계 수
     */
    public void recordQualitySuccess(long startedAtNanos, int deletedCount) {
        deleted("recommendation_quality_aggregate", deletedCount);
        qualityConsecutiveFailures.set(0);
        recordSuccess(QUALITY_OPERATION, startedAtNanos, qualityLastSuccessEpochSeconds);
    }

    /**
     * 추천 품질 집계 보존 처리 실패를 기록한다.
     *
     * @param startedAtNanos 처리를 시작한 단조 시계 시각
     */
    public void recordQualityFailure(long startedAtNanos) {
        qualityFailures.increment();
        qualityConsecutiveFailures.incrementAndGet();
        duration(QUALITY_OPERATION, "failure", startedAtNanos);
    }

    /**
     * 검색 이력 원본 유형별 삭제 대상 적체 수를 갱신한다.
     *
     * @param backlog Repository에서 조회한 유형별 삭제 대상 수
     */
    public void recordHistoryBacklog(
            FoodSearchDataLifecycleBacklogService.HistoryBacklog backlog
    ) {
        exposureBacklog.set(backlog.exposureCount());
        selectionBacklog.set(backlog.selectionCount());
        sessionBacklog.set(backlog.sessionCount());
    }

    /**
     * 추천 품질 집계 삭제 대상 적체 수를 갱신한다.
     *
     * @param count 삭제 대상 집계 수
     */
    public void recordQualityBacklog(long count) {
        qualityBacklog.set(count);
    }

    /**
     * 작업 성공 시각과 성공 처리 시간을 함께 기록한다.
     *
     * @param operation 수명주기 작업 종류
     * @param startedAtNanos 처리를 시작한 단조 시계 시각
     * @param lastSuccessEpochSeconds 마지막 성공 시각을 보관하는 gauge 값
     */
    private void recordSuccess(
            String operation,
            long startedAtNanos,
            AtomicLong lastSuccessEpochSeconds
    ) {
        lastSuccessEpochSeconds.set(System.currentTimeMillis() / 1_000);
        duration(operation, "success", startedAtNanos);
    }

    /**
     * 데이터 유형별 삭제 행 수를 누적한다.
     *
     * @param dataType 삭제한 원본 또는 집계 데이터 종류
     * @param count 삭제한 행 수
     */
    private void deleted(String dataType, int count) {
        Counter.builder(DELETED_METRIC)
                .description("데이터 수명주기 작업으로 삭제한 행 수")
                .tag("data_type", dataType)
                .register(registry)
                .increment(count);
    }

    /**
     * 수명주기 작업별 실패 횟수 counter를 등록한다.
     *
     * @param operation 수명주기 작업 종류
     * @return 등록된 실패 횟수 counter
     */
    private Counter failureCounter(String operation) {
        return Counter.builder(FAILURE_METRIC)
                .description("데이터 수명주기 작업 실패 횟수")
                .tag("operation", operation)
                .register(registry);
    }

    /**
     * 작업 종류와 사유를 고정 태그로 사용하는 counter를 등록한다.
     *
     * @param name 지표 이름
     * @param description 지표 설명
     * @param operation 수명주기 작업 종류
     * @param reason 처리 사유
     * @return 등록된 counter
     */
    private Counter counter(
            String name,
            String description,
            String operation,
            String reason
    ) {
        return Counter.builder(name)
                .description(description)
                .tag("operation", operation)
                .tag("reason", reason)
                .register(registry);
    }

    /**
     * 작업별 마지막 성공 Unix 시각을 제공하는 gauge를 등록한다.
     *
     * @param operation 수명주기 작업 종류
     * @param value 마지막 성공 시각을 초 단위로 보관하는 값
     */
    private void lastSuccessGauge(String operation, AtomicLong value) {
        Gauge.builder(LAST_SUCCESS_METRIC, value, AtomicLong::doubleValue)
                .description("데이터 수명주기 작업의 마지막 성공 Unix 시각")
                .tag("operation", operation)
                .baseUnit("seconds")
                .register(registry);
    }

    /**
     * 작업별 연속 실패 횟수를 제공하는 gauge를 등록한다.
     *
     * @param operation 수명주기 작업 종류
     * @param value 연속 실패 횟수를 보관하는 값
     */
    private void consecutiveFailureGauge(String operation, AtomicLong value) {
        Gauge.builder(CONSECUTIVE_FAILURE_METRIC, value, AtomicLong::doubleValue)
                .description("데이터 수명주기 작업의 연속 실패 횟수")
                .tag("operation", operation)
                .register(registry);
    }

    /**
     * 데이터 유형별 삭제 대상 적체 수를 제공하는 gauge를 등록한다.
     *
     * @param dataType 원본 또는 집계 데이터 종류
     * @param value 삭제 대상 수를 보관하는 값
     */
    private void backlogGauge(String dataType, AtomicLong value) {
        Gauge.builder(BACKLOG_METRIC, value, AtomicLong::doubleValue)
                .description("보존 기간이 지나 삭제 대상이 된 행 수")
                .tag("data_type", dataType)
                .register(registry);
    }

    /**
     * 작업 종류와 결과별 처리 시간을 기록한다.
     *
     * @param operation 수명주기 작업 종류
     * @param result 성공, 생략 또는 실패 결과
     * @param startedAtNanos 처리를 시작한 단조 시계 시각
     */
    private void duration(String operation, String result, long startedAtNanos) {
        Duration elapsed = Duration.ofNanos(
                Math.max(0, System.nanoTime() - startedAtNanos)
        );
        Timer.builder(DURATION_METRIC)
                .description("데이터 수명주기 작업 처리 시간")
                .tag("operation", operation)
                .tag("result", result)
                .publishPercentileHistogram()
                .register(registry)
                .record(elapsed);
    }
}
