package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.recommendfood.batch.config.FoodSearchPreferenceAggregationProperties;

@ExtendWith(MockitoExtension.class)
class FoodSearchPreferenceAggregationCoordinatorTest {

    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final Instant CALCULATED_AT = Instant.parse("2026-07-28T12:00:00Z");

    @Mock
    FoodSearchPreferenceAggregationService aggregationService;

    @Mock
    FoodSearchPreferenceCacheInvalidator cacheInvalidator;

    FoodSearchPreferenceAggregationCoordinator coordinator;

    @BeforeEach
    void setUp() {
        coordinator = new FoodSearchPreferenceAggregationCoordinator(
                aggregationService,
                cacheInvalidator,
                properties()
        );
    }

    @DisplayName("회원 집계가 반환된 뒤 동일 정책 버전의 캐시를 무효화한다")
    @Test
    void invalidatesCacheAfterAggregation() {
        given(aggregationService.aggregate(MEMBER_ID, CALCULATED_AT)).willReturn(4);

        assertThat(coordinator.aggregateAndInvalidate(MEMBER_ID, CALCULATED_AT))
                .isEqualTo(4);

        InOrder order = inOrder(aggregationService, cacheInvalidator);
        order.verify(aggregationService).aggregate(MEMBER_ID, CALCULATED_AT);
        order.verify(cacheInvalidator).invalidate(MEMBER_ID, "v1");
    }

    @DisplayName("Redis 캐시 무효화 실패는 완료된 DB 집계 결과를 실패시키지 않는다")
    @Test
    void keepsAggregationResultWhenInvalidationFails() {
        given(aggregationService.aggregate(MEMBER_ID, CALCULATED_AT)).willReturn(3);
        org.mockito.BDDMockito.willThrow(new IllegalStateException("redis unavailable"))
                .given(cacheInvalidator)
                .invalidate(MEMBER_ID, "v1");

        assertThat(coordinator.aggregateAndInvalidate(MEMBER_ID, CALCULATED_AT))
                .isEqualTo(3);
        verify(cacheInvalidator).invalidate(MEMBER_ID, "v1");
    }

    private FoodSearchPreferenceAggregationProperties properties() {
        return new FoodSearchPreferenceAggregationProperties(
                true,
                "0 0 5 * * *",
                100,
                new BigDecimal("4.0"),
                new BigDecimal("3.0"),
                new BigDecimal("2.0"),
                new BigDecimal("1.0"),
                Duration.ofDays(30),
                Duration.ofDays(90),
                "v1"
        );
    }
}
