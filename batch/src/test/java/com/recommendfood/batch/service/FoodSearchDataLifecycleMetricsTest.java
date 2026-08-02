package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class FoodSearchDataLifecycleMetricsTest {

    @DisplayName("원본·집계 삭제 건수와 성공·생략·실패 결과를 기록한다")
    @Test
    void recordsLifecycleOutcomes() {
        var registry = new SimpleMeterRegistry();
        var metrics = new FoodSearchDataLifecycleMetrics(registry);
        long startedAtNanos = System.nanoTime();

        metrics.recordHistorySuccess(startedAtNanos, 3, 2, 1);
        metrics.recordHistorySkipped(startedAtNanos);
        metrics.recordHistoryFailure(startedAtNanos);
        metrics.recordQualitySuccess(startedAtNanos, 4);
        metrics.recordQualityFailure(startedAtNanos);
        metrics.recordHistoryBacklog(
                new FoodSearchDataLifecycleBacklogService.HistoryBacklog(7, 6, 5)
        );
        metrics.recordQualityBacklog(4);

        assertThat(deleted(registry, "recommendation_exposure_event")).isEqualTo(3);
        assertThat(deleted(registry, "food_selection_event")).isEqualTo(2);
        assertThat(deleted(registry, "food_search_session")).isEqualTo(1);
        assertThat(deleted(registry, "recommendation_quality_aggregate")).isEqualTo(4);
        assertThat(registry.get(FoodSearchDataLifecycleMetrics.SKIPPED_METRIC)
                .tag("operation", "search_history_retention")
                .tag("reason", "aggregation_incomplete")
                .counter()
                .count()).isEqualTo(1);
        assertThat(failures(registry, "search_history_retention")).isEqualTo(1);
        assertThat(failures(registry, "recommendation_quality_retention")).isEqualTo(1);
        assertThat(duration(registry, "search_history_retention", "success"))
                .isEqualTo(1);
        assertThat(duration(registry, "search_history_retention", "skipped"))
                .isEqualTo(1);
        assertThat(duration(registry, "search_history_retention", "failure"))
                .isEqualTo(1);
        assertThat(duration(registry, "recommendation_quality_retention", "success"))
                .isEqualTo(1);
        assertThat(duration(registry, "recommendation_quality_retention", "failure"))
                .isEqualTo(1);
        assertThat(lastSuccess(registry, "search_history_retention")).isPositive();
        assertThat(lastSuccess(registry, "recommendation_quality_retention")).isPositive();
        assertThat(consecutiveFailures(registry, "search_history_retention"))
                .isEqualTo(1);
        assertThat(consecutiveFailures(registry, "recommendation_quality_retention"))
                .isEqualTo(1);
        assertThat(backlog(registry, "recommendation_exposure_event")).isEqualTo(7);
        assertThat(backlog(registry, "food_selection_event")).isEqualTo(6);
        assertThat(backlog(registry, "food_search_session")).isEqualTo(5);
        assertThat(backlog(registry, "recommendation_quality_aggregate")).isEqualTo(4);
    }

    @DisplayName("데이터 수명주기 지표에 회원 식별자 태그를 등록하지 않는다")
    @Test
    void excludesMemberIdentifierTags() {
        var registry = new SimpleMeterRegistry();
        var metrics = new FoodSearchDataLifecycleMetrics(registry);

        metrics.recordHistorySuccess(System.nanoTime(), 1, 1, 1);
        metrics.recordHistorySkipped(System.nanoTime());
        metrics.recordHistoryFailure(System.nanoTime());
        metrics.recordQualitySuccess(System.nanoTime(), 1);
        metrics.recordQualityFailure(System.nanoTime());

        assertThat(registry.getMeters())
                .flatExtracting(meter -> meter.getId().getTags())
                .extracting(tag -> tag.getKey().toLowerCase())
                .noneMatch(key -> key.contains("member"));
    }

    @DisplayName("성공하면 해당 보존 작업의 연속 실패 횟수를 초기화한다")
    @Test
    void resetsConsecutiveFailuresAfterSuccess() {
        var registry = new SimpleMeterRegistry();
        var metrics = new FoodSearchDataLifecycleMetrics(registry);

        metrics.recordHistoryFailure(System.nanoTime());
        metrics.recordHistoryFailure(System.nanoTime());
        assertThat(consecutiveFailures(registry, "search_history_retention"))
                .isEqualTo(2);

        metrics.recordHistorySuccess(System.nanoTime(), 0, 0, 0);

        assertThat(consecutiveFailures(registry, "search_history_retention"))
                .isZero();
    }

    /**
     * 데이터 유형별 삭제 누적값을 조회한다.
     *
     * @param registry 테스트 지표 저장소
     * @param dataType 원본 또는 집계 데이터 종류
     * @return 누적 삭제 행 수
     */
    private double deleted(SimpleMeterRegistry registry, String dataType) {
        return registry.get(FoodSearchDataLifecycleMetrics.DELETED_METRIC)
                .tag("data_type", dataType)
                .counter()
                .count();
    }

    /**
     * 작업별 실패 누적값을 조회한다.
     *
     * @param registry 테스트 지표 저장소
     * @param operation 수명주기 작업 종류
     * @return 누적 실패 횟수
     */
    private double failures(SimpleMeterRegistry registry, String operation) {
        return registry.get(FoodSearchDataLifecycleMetrics.FAILURE_METRIC)
                .tag("operation", operation)
                .counter()
                .count();
    }

    /**
     * 작업 종류와 결과에 해당하는 처리 시간 기록 횟수를 조회한다.
     *
     * @param registry 테스트 지표 저장소
     * @param operation 수명주기 작업 종류
     * @param result 처리 결과
     * @return timer 기록 횟수
     */
    private long duration(
            SimpleMeterRegistry registry,
            String operation,
            String result
    ) {
        return registry.get(FoodSearchDataLifecycleMetrics.DURATION_METRIC)
                .tag("operation", operation)
                .tag("result", result)
                .timer()
                .count();
    }

    /**
     * 작업별 마지막 성공 Unix 시각을 조회한다.
     *
     * @param registry 테스트 지표 저장소
     * @param operation 수명주기 작업 종류
     * @return 마지막 성공 Unix 시각(초)
     */
    private double lastSuccess(SimpleMeterRegistry registry, String operation) {
        return registry.get(FoodSearchDataLifecycleMetrics.LAST_SUCCESS_METRIC)
                .tag("operation", operation)
                .gauge()
                .value();
    }

    /**
     * 작업별 연속 실패 횟수를 조회한다.
     *
     * @param registry 테스트 지표 저장소
     * @param operation 수명주기 작업 종류
     * @return 현재 연속 실패 횟수
     */
    private double consecutiveFailures(
            SimpleMeterRegistry registry,
            String operation
    ) {
        return registry.get(FoodSearchDataLifecycleMetrics.CONSECUTIVE_FAILURE_METRIC)
                .tag("operation", operation)
                .gauge()
                .value();
    }

    /**
     * 데이터 유형별 삭제 대상 적체 수를 조회한다.
     *
     * @param registry 테스트 지표 저장소
     * @param dataType 원본 또는 집계 데이터 종류
     * @return 현재 삭제 대상 수
     */
    private double backlog(SimpleMeterRegistry registry, String dataType) {
        return registry.get(FoodSearchDataLifecycleMetrics.BACKLOG_METRIC)
                .tag("data_type", dataType)
                .gauge()
                .value();
    }
}
