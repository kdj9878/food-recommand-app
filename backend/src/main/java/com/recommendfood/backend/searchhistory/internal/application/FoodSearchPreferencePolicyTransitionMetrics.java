package com.recommendfood.backend.searchhistory.internal.application;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * 검색 점수 정책 버전 전환 검증 결과와 집계 준비 상태를 기록한다.
 */
@Component
public class FoodSearchPreferencePolicyTransitionMetrics {

    private static final String VALIDATION_METRIC =
            "recommend.food.search.preference.policy.validation";

    private final MeterRegistry registry;
    private final AtomicLong memberCount = new AtomicLong();
    private final AtomicLong latestAggregateAgeSeconds = new AtomicLong();

    /**
     * 정책 전환 상태 gauge를 등록한다.
     *
     * @param registry 애플리케이션 지표 저장소
     */
    public FoodSearchPreferencePolicyTransitionMetrics(MeterRegistry registry) {
        this.registry = registry;
        Gauge.builder(
                        "recommend.food.search.preference.policy.members",
                        memberCount,
                        AtomicLong::get
                )
                .description("현재 정책 버전으로 집계된 고유 회원 수")
                .register(registry);
        Gauge.builder(
                        "recommend.food.search.preference.policy.aggregate.age",
                        latestAggregateAgeSeconds,
                        AtomicLong::get
                )
                .baseUnit("seconds")
                .description("현재 정책 버전의 최신 집계 결과 경과 시간")
                .register(registry);
    }

    /**
     * 정책 전환 검증이 비활성화된 시작을 기록한다.
     */
    public void recordSkipped() {
        increment("skipped");
    }

    /**
     * 집계 회원 수 기준 미달을 기록한다.
     *
     * @param count 조회된 고유 회원 수
     */
    public void recordInsufficientMembers(long count) {
        memberCount.set(count);
        increment("insufficient_members");
    }

    /**
     * 최신 집계 시각이 없는 상태를 기록한다.
     *
     * @param count 조회된 고유 회원 수
     */
    public void recordMissingLatestAggregate(long count) {
        memberCount.set(count);
        increment("missing_latest");
    }

    /**
     * 오래된 집계 결과를 기록한다.
     *
     * @param count 조회된 고유 회원 수
     * @param latestCalculatedAt 최신 집계 계산 시각
     * @param now 검증 기준 시각
     */
    public void recordStale(long count, Instant latestCalculatedAt, Instant now) {
        recordSnapshot(count, latestCalculatedAt, now);
        increment("stale");
    }

    /**
     * 정책 전환 검증 성공과 집계 상태를 기록한다.
     *
     * @param count 조회된 고유 회원 수
     * @param latestCalculatedAt 최신 집계 계산 시각
     * @param now 검증 기준 시각
     */
    public void recordSuccess(long count, Instant latestCalculatedAt, Instant now) {
        recordSnapshot(count, latestCalculatedAt, now);
        increment("success");
    }

    private void recordSnapshot(long count, Instant latestCalculatedAt, Instant now) {
        memberCount.set(count);
        latestAggregateAgeSeconds.set(Math.max(
                0,
                Duration.between(latestCalculatedAt, now).toSeconds()
        ));
    }

    private void increment(String result) {
        Counter.builder(VALIDATION_METRIC)
                .description("검색 점수 정책 버전 전환 검증 횟수")
                .tag("result", result)
                .register(registry)
                .increment();
    }
}
