package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.recommendfood.batch.config.FoodSearchPreferenceAggregationProperties;
import com.recommendfood.batch.repository.FoodRecommendationExposureEventRepository;
import com.recommendfood.batch.repository.FoodRecommendationQualityAggregateRepository;
import com.recommendfood.common.domain.searchhistory.FoodRecommendationQualityAggregate;
import com.recommendfood.common.domain.searchhistory.FoodRecommendationType;

@ExtendWith(MockitoExtension.class)
class FoodRecommendationQualityAggregationServiceTest {

    private static final LocalDate DATE = LocalDate.of(2026, 7, 27);
    private static final Instant CALCULATED_AT =
            Instant.parse("2026-07-28T05:30:00Z");
    private static final Instant FROM = Instant.parse("2026-07-27T00:00:00Z");
    private static final Instant TO = Instant.parse("2026-07-28T00:00:00Z");

    @Mock
    FoodRecommendationExposureEventRepository eventRepository;

    @Mock
    FoodRecommendationQualityAggregateRepository aggregateRepository;

    @DisplayName("선택률과 평균 위치와 다양성 및 반복 노출 비율을 일별 집계한다")
    @Test
    void aggregatesDailyRecommendationQuality() {
        given(eventRepository.countExposures(
                eq("v2"), any(FoodRecommendationType.class), eq(FROM), eq(TO)
        )).willAnswer(invocation ->
                invocation.getArgument(1) == FoodRecommendationType.PERSONALIZED
                        ? 10L : 0L
        );
        given(eventRepository.countSelections(
                eq("v2"), any(FoodRecommendationType.class), eq(FROM), eq(TO)
        )).willAnswer(invocation ->
                invocation.getArgument(1) == FoodRecommendationType.PERSONALIZED
                        ? 4L : 0L
        );
        given(eventRepository.countDistinctFoods(
                eq("v2"), any(FoodRecommendationType.class), eq(FROM), eq(TO)
        )).willAnswer(invocation ->
                invocation.getArgument(1) == FoodRecommendationType.PERSONALIZED
                        ? 6L : 0L
        );
        given(eventRepository.averageSelectedPosition(
                eq("v2"), any(FoodRecommendationType.class), eq(FROM), eq(TO)
        )).willAnswer(invocation ->
                invocation.getArgument(1) == FoodRecommendationType.PERSONALIZED
                        ? 1.25
                        : null
        );
        given(aggregateRepository.save(
                org.mockito.ArgumentMatchers.any(FoodRecommendationQualityAggregate.class)
        )).willAnswer(invocation -> invocation.getArgument(0));

        var results = service().aggregate(
                DATE,
                CALCULATED_AT
        );
        FoodRecommendationQualityAggregate result = results.stream()
                .filter(candidate -> candidate.getRecommendationType()
                        == FoodRecommendationType.PERSONALIZED)
                .findFirst()
                .orElseThrow();

        assertThat(results).extracting(FoodRecommendationQualityAggregate::getRecommendationType)
                .containsExactly(
                        FoodRecommendationType.COMMON,
                        FoodRecommendationType.PERSONALIZED
                );
        assertThat(result.getSelectionRate()).isEqualByComparingTo("0.4");
        assertThat(result.getAverageSelectedPosition()).isEqualByComparingTo("1.2500");
        assertThat(result.getFoodDiversityRate()).isEqualByComparingTo("0.6");
        assertThat(result.getRepeatExposureRate()).isEqualByComparingTo("0.4");
        verify(aggregateRepository)
                .deleteByAggregationDateAndPolicyVersionAndRecommendationType(
                        DATE,
                        "v2",
                        FoodRecommendationType.PERSONALIZED
                );
    }

    @DisplayName("노출이 없으면 비율은 0이고 평균 선택 위치는 비어 있다")
    @Test
    void aggregatesEmptyDay() {
        given(eventRepository.averageSelectedPosition(
                eq("v2"), any(FoodRecommendationType.class), eq(FROM), eq(TO)
        )).willReturn(null);
        given(aggregateRepository.save(
                org.mockito.ArgumentMatchers.any(FoodRecommendationQualityAggregate.class)
        )).willAnswer(invocation -> invocation.getArgument(0));

        FoodRecommendationQualityAggregate result = service().aggregate(
                DATE,
                CALCULATED_AT
        ).stream().filter(candidate -> candidate.getRecommendationType()
                == FoodRecommendationType.PERSONALIZED).findFirst().orElseThrow();

        assertThat(result.getSelectionRate()).isZero();
        assertThat(result.getFoodDiversityRate()).isZero();
        assertThat(result.getRepeatExposureRate()).isEqualByComparingTo(BigDecimal.ONE);
        assertThat(result.getAverageSelectedPosition()).isNull();
    }

    private FoodRecommendationQualityAggregationService service() {
        return new FoodRecommendationQualityAggregationService(
                eventRepository,
                aggregateRepository,
                new FoodSearchPreferenceAggregationProperties(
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
                )
        );
    }
}
