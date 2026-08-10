package com.recommendfood.batch.service;

import java.time.Duration;

import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

/**
 * 먹방 수집 실행 결과와 처리량을 Prometheus용 지표로 기록한다.
 *
 * <p>고카디널리티를 방지하기 위해 음식명이나 회원 식별자는 태그로 사용하지 않는다.</p>
 */
@Component
public class MukbangCollectionMetrics {

    public static final String EXECUTION_METRIC = "mukbang_collection_executions_total";
    public static final String FOOD_METRIC = "mukbang_collection_foods_total";
    public static final String VIDEO_METRIC = "mukbang_collection_videos_total";
    public static final String QUOTA_METRIC = "mukbang_collection_youtube_quota_units_total";
    public static final String DURATION_METRIC = "mukbang_collection_duration";

    private final MeterRegistry registry;
    private final Counter successCounter;
    private final Counter failureCounter;
    private final Counter foodCounter;
    private final Counter videoCounter;
    private final Counter quotaCounter;

    /**
     * 먹방 수집 지표 기록기를 생성한다.
     *
     * @param registry 지표를 등록할 Micrometer 레지스트리
     */
    public MukbangCollectionMetrics(MeterRegistry registry) {
        this.registry = registry;
        this.successCounter = executionCounter("success");
        this.failureCounter = executionCounter("failure");
        this.foodCounter = Counter.builder(FOOD_METRIC).register(registry);
        this.videoCounter = Counter.builder(VIDEO_METRIC).register(registry);
        this.quotaCounter = Counter.builder(QUOTA_METRIC).register(registry);
    }

    /**
     * 성공한 실행의 처리량과 소요 시간을 기록한다.
     *
     * @param result 수집 결과
     * @param duration 전체 처리 시간
     */
    public void recordSuccess(MukbangCollectionResult result, Duration duration) {
        successCounter.increment();
        foodCounter.increment(result.selectedFoods());
        videoCounter.increment(result.upsertedVideos());
        quotaCounter.increment(result.usedQuotaUnits());
        durationTimer("success").record(duration);
    }

    /**
     * 실패한 실행의 횟수와 실패 시점까지의 소요 시간을 기록한다.
     *
     * @param duration 실패까지의 처리 시간
     */
    public void recordFailure(Duration duration) {
        failureCounter.increment();
        durationTimer("failure").record(duration);
    }

    /** 실행 결과별 카운터 생성 */
    private Counter executionCounter(String result) {
        return Counter.builder(EXECUTION_METRIC)
                .tag("result", result)
                .register(registry);
    }

    /** 실행 결과별 처리 시간 타이머 조회 */
    private Timer durationTimer(String result) {
        return Timer.builder(DURATION_METRIC)
                .tag("result", result)
                .register(registry);
    }
}
