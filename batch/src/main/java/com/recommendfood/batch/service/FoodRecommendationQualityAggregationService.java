package com.recommendfood.batch.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.batch.config.FoodSearchPreferenceAggregationProperties;
import com.recommendfood.batch.repository.FoodRecommendationExposureEventRepository;
import com.recommendfood.batch.repository.FoodRecommendationQualityAggregateRepository;
import com.recommendfood.common.domain.searchhistory.FoodRecommendationQualityAggregate;

/**
 * 추천 노출·선택 원본 이벤트를 UTC 일자별 품질 지표로 집계한다.
 */
@Service
public class FoodRecommendationQualityAggregationService {

    private static final int RATE_SCALE = 8;

    private final FoodRecommendationExposureEventRepository eventRepository;
    private final FoodRecommendationQualityAggregateRepository aggregateRepository;
    private final FoodSearchPreferenceAggregationProperties preferenceProperties;

    public FoodRecommendationQualityAggregationService(
            FoodRecommendationExposureEventRepository eventRepository,
            FoodRecommendationQualityAggregateRepository aggregateRepository,
            FoodSearchPreferenceAggregationProperties preferenceProperties
    ) {
        this.eventRepository = eventRepository;
        this.aggregateRepository = aggregateRepository;
        this.preferenceProperties = preferenceProperties;
    }

    /**
     * 지정한 UTC 일자의 추천 품질 결과를 다시 계산해 저장한다.
     */
    @Transactional
    public FoodRecommendationQualityAggregate aggregate(
            LocalDate aggregationDate,
            Instant calculatedAt
    ) {
        Instant from = aggregationDate.atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant to = aggregationDate.plusDays(1)
                .atStartOfDay()
                .toInstant(ZoneOffset.UTC);
        String policyVersion = preferenceProperties.policyVersion();
        long exposureCount = eventRepository.countExposures(policyVersion, from, to);
        long selectionCount = eventRepository.countSelections(policyVersion, from, to);
        long distinctFoodCount =
                eventRepository.countDistinctFoods(policyVersion, from, to);
        Double averagePosition =
                eventRepository.averageSelectedPosition(policyVersion, from, to);
        BigDecimal selectionRate = ratio(selectionCount, exposureCount);
        BigDecimal diversityRate = ratio(distinctFoodCount, exposureCount);
        BigDecimal repeatRate = BigDecimal.ONE.subtract(diversityRate);

        aggregateRepository.deleteByAggregationDateAndPolicyVersion(
                aggregationDate,
                policyVersion
        );
        return aggregateRepository.save(FoodRecommendationQualityAggregate.create(
                aggregationDate,
                policyVersion,
                exposureCount,
                selectionCount,
                selectionRate,
                averagePosition == null
                        ? null
                        : BigDecimal.valueOf(averagePosition).setScale(
                                4,
                                RoundingMode.HALF_UP
                        ),
                diversityRate,
                repeatRate,
                calculatedAt
        ));
    }

    private BigDecimal ratio(long numerator, long denominator) {
        if (denominator == 0) {
            return BigDecimal.ZERO.setScale(RATE_SCALE);
        }
        return BigDecimal.valueOf(numerator)
                .divide(
                        BigDecimal.valueOf(denominator),
                        RATE_SCALE,
                        RoundingMode.HALF_UP
                );
    }
}
