package com.recommendfood.batch.service;

import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

/** Apple token 철회 처리 결과 지표. */
@Component
public class AppleTokenRevocationMetrics {
    private static final String METRIC_NAME = "recommend.food.apple.token.revocation";
    private final MeterRegistry registry;

    /** Batch meter registry에 철회 지표를 연결한다. */
    public AppleTokenRevocationMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    /** 성공 결과를 기록한다. */
    public void success() { increment("success"); }

    /** 재시도 예약 결과를 기록한다. */
    public void retry() { increment("retry"); }

    /** 최대 시도 소진 결과를 기록한다. */
    public void exhausted() { increment("exhausted"); }

    /** 작업별 예상하지 못한 실행 오류를 기록한다. */
    public void executionFailure() { increment("execution_failure"); }

    private void increment(String result) {
        Counter.builder(METRIC_NAME)
                .description("Apple refresh token 철회 작업 처리 결과")
                .tag("result", result)
                .register(registry)
                .increment();
    }
}
