package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import com.recommendfood.batch.config.FoodSearchPreferenceAggregationProperties;
import com.recommendfood.batch.repository.FoodRecommendationExposureEventRepository;
import com.recommendfood.batch.repository.FoodRecommendationQualityAggregateRepository;
import com.recommendfood.common.domain.searchhistory.FoodRecommendationExposureEvent;
import com.recommendfood.common.domain.searchhistory.FoodRecommendationQualityAggregate;
import com.recommendfood.common.domain.searchhistory.FoodRecommendationType;

/**
 * 공통 추천과 개인화 추천의 일별 품질 분리를 H2 DB로 검증한다.
 */
@DataJpaTest
class FoodRecommendationQualityTypeDatabaseIntegrationTest {

    private static final LocalDate DATE = LocalDate.of(2026, 8, 2);
    private static final Instant EXPOSED_AT = Instant.parse("2026-08-02T12:00:00Z");

    @Autowired
    private FoodRecommendationExposureEventRepository eventRepository;

    @Autowired
    private FoodRecommendationQualityAggregateRepository aggregateRepository;

    @DisplayName("추천 품질 결과를 공통 추천과 개인화 추천으로 나누어 저장한다")
    @Test
    void aggregatesCommonAndPersonalizedRecommendationsSeparately() {
        FoodRecommendationExposureEvent common = event(FoodRecommendationType.COMMON, 1L);
        FoodRecommendationExposureEvent personalized = event(
                FoodRecommendationType.PERSONALIZED,
                2L
        );
        personalized.select(UUID.randomUUID(), EXPOSED_AT.plusSeconds(10));
        eventRepository.saveAllAndFlush(List.of(common, personalized));

        List<FoodRecommendationQualityAggregate> results = service().aggregate(
                DATE,
                EXPOSED_AT.plus(Duration.ofDays(1))
        );

        assertThat(results)
                .extracting(
                        FoodRecommendationQualityAggregate::getRecommendationType,
                        FoodRecommendationQualityAggregate::getExposureCount,
                        FoodRecommendationQualityAggregate::getSelectionCount
                )
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(
                                FoodRecommendationType.COMMON,
                                1L,
                                0L
                        ),
                        org.assertj.core.groups.Tuple.tuple(
                                FoodRecommendationType.PERSONALIZED,
                                1L,
                                1L
                        )
                );
    }

    /** 추천 유형이 지정된 품질 원본 이벤트를 생성한다. */
    private FoodRecommendationExposureEvent event(
            FoodRecommendationType recommendationType,
            long foodId
    ) {
        return FoodRecommendationExposureEvent.create(
                UUID.randomUUID(),
                UUID.randomUUID(),
                foodId,
                0,
                "v1",
                recommendationType,
                EXPOSED_AT
        );
    }

    /** 테스트 정책을 사용하는 품질 집계 서비스를 생성한다. */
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
                        "v1"
                )
        );
    }
}
