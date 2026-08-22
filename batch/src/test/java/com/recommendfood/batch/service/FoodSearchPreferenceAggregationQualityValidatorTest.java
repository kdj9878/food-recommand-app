package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.recommendfood.batch.config.FoodSearchPreferenceAggregationProperties;
import com.recommendfood.batch.config.FoodSearchPreferenceAggregationQualityProperties;
import com.recommendfood.batch.config.HistoryUsageConsentBatchProperties;
import com.recommendfood.batch.repository.FoodSearchPreferenceAggregateRepository;
import com.recommendfood.batch.repository.FoodSearchSessionBatchRepository;

@ExtendWith(MockitoExtension.class)
class FoodSearchPreferenceAggregationQualityValidatorTest {

    private static final Instant CALCULATED_AT =
            Instant.parse("2026-07-28T12:00:00Z");

    @Mock
    FoodSearchSessionBatchRepository sessionRepository;

    @Mock
    FoodSearchPreferenceAggregateRepository aggregateRepository;

    @DisplayName("집계 회원 비율이 기준 이상이고 비정상 점수가 없으면 통과한다")
    @Test
    void acceptsValidAggregationOutput() {
        given(sessionRepository.countAggregationTargetMembers(
                CALCULATED_AT.minus(Duration.ofDays(90)),
                "privacy-v1"
        )).willReturn(100L);
        given(aggregateRepository.countAggregatedMembers("v2", CALCULATED_AT))
                .willReturn(95L);
        given(aggregateRepository.countInvalidScores("v2", CALCULATED_AT))
                .willReturn(0L);

        var result = validator(false).validate(CALCULATED_AT);

        assertThat(result.valid()).isTrue();
        assertThat(result.memberCoverage()).isEqualByComparingTo("0.9500");
    }

    @DisplayName("집계 대상 회원이 없으면 회원 집계 비율을 1로 계산한다")
    @Test
    void treatsEmptyTargetAsFullCoverage() {
        given(sessionRepository.countAggregationTargetMembers(
                CALCULATED_AT.minus(Duration.ofDays(90)),
                "privacy-v1"
        )).willReturn(0L);
        given(aggregateRepository.countAggregatedMembers("v2", CALCULATED_AT))
                .willReturn(0L);
        given(aggregateRepository.countInvalidScores("v2", CALCULATED_AT))
                .willReturn(0L);

        assertThat(validator(false).validate(CALCULATED_AT).memberCoverage())
                .isEqualByComparingTo(BigDecimal.ONE);
    }

    @DisplayName("품질 미달을 경고로 설정하면 실패 결과를 반환한다")
    @Test
    void returnsInvalidResultForWarningMode() {
        given(sessionRepository.countAggregationTargetMembers(
                CALCULATED_AT.minus(Duration.ofDays(90)),
                "privacy-v1"
        )).willReturn(100L);
        given(aggregateRepository.countAggregatedMembers("v2", CALCULATED_AT))
                .willReturn(89L);
        given(aggregateRepository.countInvalidScores("v2", CALCULATED_AT))
                .willReturn(1L);

        var result = validator(false).validate(CALCULATED_AT);

        assertThat(result.valid()).isFalse();
        assertThat(result.invalidScoreCount()).isEqualTo(1);
    }

    @DisplayName("품질 미달을 실패로 설정하면 예외를 발생시킨다")
    @Test
    void rejectsInvalidResultForFailureMode() {
        given(sessionRepository.countAggregationTargetMembers(
                CALCULATED_AT.minus(Duration.ofDays(90)),
                "privacy-v1"
        )).willReturn(100L);
        given(aggregateRepository.countAggregatedMembers("v2", CALCULATED_AT))
                .willReturn(80L);
        given(aggregateRepository.countInvalidScores("v2", CALCULATED_AT))
                .willReturn(0L);

        assertThatThrownBy(() -> validator(true).validate(CALCULATED_AT))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("memberCoverage=0.8000");
    }

    private FoodSearchPreferenceAggregationQualityValidator validator(
            boolean failOnViolation
    ) {
        return new FoodSearchPreferenceAggregationQualityValidator(
                sessionRepository,
                aggregateRepository,
                aggregationProperties(),
                new FoodSearchPreferenceAggregationQualityProperties(
                        true,
                        new BigDecimal("0.9"),
                        failOnViolation
                ),
                new HistoryUsageConsentBatchProperties("privacy-v1")
        );
    }

    private FoodSearchPreferenceAggregationProperties aggregationProperties() {
        return new FoodSearchPreferenceAggregationProperties(
                true,
                "0 0 5 * * *",
                100,
                BigDecimal.valueOf(4),
                BigDecimal.valueOf(3),
                BigDecimal.valueOf(2),
                BigDecimal.ONE,
                Duration.ofDays(30),
                Duration.ofDays(90),
                "v2"
        );
    }
}
