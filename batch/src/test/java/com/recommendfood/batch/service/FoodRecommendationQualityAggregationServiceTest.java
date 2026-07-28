package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.assertThat;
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
        given(eventRepository.countExposures("v2", FROM, TO)).willReturn(10L);
        given(eventRepository.countSelections("v2", FROM, TO)).willReturn(4L);
        given(eventRepository.countDistinctFoods("v2", FROM, TO)).willReturn(6L);
        given(eventRepository.averageSelectedPosition("v2", FROM, TO))
                .willReturn(1.25);
        given(aggregateRepository.save(
                org.mockito.ArgumentMatchers.any(FoodRecommendationQualityAggregate.class)
        )).willAnswer(invocation -> invocation.getArgument(0));

        FoodRecommendationQualityAggregate result = service().aggregate(
                DATE,
                CALCULATED_AT
        );

        assertThat(result.getSelectionRate()).isEqualByComparingTo("0.4");
        assertThat(result.getAverageSelectedPosition()).isEqualByComparingTo("1.2500");
        assertThat(result.getFoodDiversityRate()).isEqualByComparingTo("0.6");
        assertThat(result.getRepeatExposureRate()).isEqualByComparingTo("0.4");
        verify(aggregateRepository).deleteByAggregationDateAndPolicyVersion(DATE, "v2");
    }

    @DisplayName("노출이 없으면 비율은 0이고 평균 선택 위치는 비어 있다")
    @Test
    void aggregatesEmptyDay() {
        given(eventRepository.averageSelectedPosition("v2", FROM, TO))
                .willReturn(null);
        given(aggregateRepository.save(
                org.mockito.ArgumentMatchers.any(FoodRecommendationQualityAggregate.class)
        )).willAnswer(invocation -> invocation.getArgument(0));

        FoodRecommendationQualityAggregate result = service().aggregate(
                DATE,
                CALCULATED_AT
        );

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
