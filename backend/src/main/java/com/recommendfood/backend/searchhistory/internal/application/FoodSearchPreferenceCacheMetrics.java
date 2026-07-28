package com.recommendfood.backend.searchhistory.internal.application;

import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * 검색 선호도 Redis 캐시의 조회 결과와 장애를 민감정보 없이 집계한다.
 */
@Component
public class FoodSearchPreferenceCacheMetrics {

    private static final String METRIC_NAME =
            "recommend.food.search.preference.cache.requests";

    private final Counter hit;
    private final Counter miss;
    private final Counter readFailure;
    private final Counter writeFailure;

    /**
     * 캐시 결과별 카운터를 등록한다.
     *
     * @param meterRegistry 애플리케이션 지표 저장소
     */
    public FoodSearchPreferenceCacheMetrics(MeterRegistry meterRegistry) {
        hit = counter(meterRegistry, "hit");
        miss = counter(meterRegistry, "miss");
        readFailure = counter(meterRegistry, "read_failure");
        writeFailure = counter(meterRegistry, "write_failure");
    }

    /**
     * Redis에서 검색 선호도를 찾은 조회를 기록한다.
     */
    public void recordHit() {
        hit.increment();
    }

    /**
     * Redis에 검색 선호도가 없어 DB를 조회한 요청을 기록한다.
     */
    public void recordMiss() {
        miss.increment();
    }

    /**
     * Redis 조회 장애로 DB fallback을 수행한 요청을 기록한다.
     */
    public void recordReadFailure() {
        readFailure.increment();
    }

    /**
     * DB 조회 결과를 Redis에 저장하지 못한 요청을 기록한다.
     */
    public void recordWriteFailure() {
        writeFailure.increment();
    }

    private Counter counter(MeterRegistry meterRegistry, String result) {
        return Counter.builder(METRIC_NAME)
                .description("검색 선호도 Redis 캐시 처리 요청 수")
                .tag("result", result)
                .register(meterRegistry);
    }
}
