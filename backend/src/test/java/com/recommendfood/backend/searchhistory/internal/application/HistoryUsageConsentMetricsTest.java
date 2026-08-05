package com.recommendfood.backend.searchhistory.internal.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class HistoryUsageConsentMetricsTest {

    @DisplayName("미동의 이벤트 차단과 철회 정리 결과를 제한된 태그로 집계한다")
    @Test
    void recordsConsentOutcomesWithoutMemberTag() {
        var registry = new SimpleMeterRegistry();
        var metrics = new HistoryUsageConsentMetrics(registry);

        for (HistoryUsageConsentMetrics.BlockedEventType type
                : HistoryUsageConsentMetrics.BlockedEventType.values()) {
            metrics.recordBlockedEvent(type);
        }
        metrics.recordWithdrawalCleanupSuccess();
        metrics.recordWithdrawalCleanupFailure();

        assertThat(registry.find("recommend.food.history.consent.blocked.events")
                .counters()).hasSize(4);
        assertThat(registry.get("recommend.food.history.consent.withdrawal.cleanup")
                .tag("result", "success").counter().count()).isEqualTo(1);
        assertThat(registry.get("recommend.food.history.consent.withdrawal.cleanup")
                .tag("result", "failure").counter().count()).isEqualTo(1);
        assertThat(registry.getMeters())
                .flatExtracting(meter -> meter.getId().getTags())
                .extracting(tag -> tag.getKey())
                .containsOnlyElementsOf(Set.of("event_type", "result"))
                .doesNotContain("member_id", "memberId");
        assertThat(registry.getMeters())
                .extracting(Meter::getId)
                .allMatch(id -> id.getTag("member_id") == null);
    }
}
