package com.recommendfood.batch.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.batch.config.FoodSearchPreferenceAggregationProperties;
import com.recommendfood.batch.repository.FoodRecommendationExposureEventRepository;
import com.recommendfood.batch.repository.FoodRecommendationQualityAggregateRepository;
import com.recommendfood.common.domain.searchhistory.FoodRecommendationQualityAggregate;
import com.recommendfood.common.domain.searchhistory.FoodRecommendationType;

/**
 * 추천 노출·선택 원본 이벤트를 UTC 일자별 품질 지표로 집계한다.
 */
@Service
public class FoodRecommendationQualityAggregationService {

    private static final int RATE_SCALE = 8;

    private final FoodRecommendationExposureEventRepository eventRepository;
    private final FoodRecommendationQualityAggregateRepository aggregateRepository;
    private final FoodSearchPreferenceAggregationProperties preferenceProperties;

    /**
     * 추천 노출 이벤트와 집계 결과 저장소를 사용하는 품질 집계 서비스를 생성한다.
     *
     * @param eventRepository 추천 노출·선택 이벤트 저장소
     * @param aggregateRepository 추천 품질 집계 결과 저장소
     * @param preferenceProperties 현재 집계 정책 버전 설정
     */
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
     *
     * <p>해당 일자와 현재 정책 버전의 기존 결과를 삭제한 뒤 다시 저장한다. 노출이 없으면
     * 선택률과 음식 다양성 비율은 0이며, 평균 선택 위치는 {@code null}이다.</p>
     *
     * @param aggregationDate UTC 기준 집계 일자
     * @param calculatedAt 결과가 계산된 시각
     * @return 공통 추천과 개인화 추천으로 나누어 다시 계산한 품질 집계 결과
     */
    @Transactional
    public List<FoodRecommendationQualityAggregate> aggregate(
            LocalDate aggregationDate,
            Instant calculatedAt
    ) {
        Instant from = aggregationDate.atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant to = aggregationDate.plusDays(1)
                .atStartOfDay()
                .toInstant(ZoneOffset.UTC);
        String policyVersion = preferenceProperties.policyVersion();
        List<FoodRecommendationQualityAggregate> results = Arrays.stream(FoodRecommendationType.values())
                .map(type -> aggregateType(
                        aggregationDate,
                        calculatedAt,
                        from,
                        to,
                        policyVersion,
                        type
                ))
                .toList();
        BatchProcessingRecorder.add(Map.of(
                "exposures", results.stream().mapToLong(FoodRecommendationQualityAggregate::getExposureCount).sum(),
                "selections", results.stream().mapToLong(FoodRecommendationQualityAggregate::getSelectionCount).sum(),
                "savedAggregates", (long) results.size()));
        return results;
    }

    /** 추천 유형 한 종류의 일별 품질 지표를 계산해 교체한다. */
    private FoodRecommendationQualityAggregate aggregateType(
            LocalDate aggregationDate,
            Instant calculatedAt,
            Instant from,
            Instant to,
            String policyVersion,
            FoodRecommendationType recommendationType
    ) {
        long exposureCount = eventRepository.countExposures(
                policyVersion,
                recommendationType,
                from,
                to
        );
        long selectionCount = eventRepository.countSelections(
                policyVersion,
                recommendationType,
                from,
                to
        );
        long distinctFoodCount =
                eventRepository.countDistinctFoods(
                        policyVersion,
                        recommendationType,
                        from,
                        to
                );
        Double averagePosition =
                eventRepository.averageSelectedPosition(
                        policyVersion,
                        recommendationType,
                        from,
                        to
                );
        BigDecimal selectionRate = ratio(selectionCount, exposureCount);
        BigDecimal diversityRate = ratio(distinctFoodCount, exposureCount);
        BigDecimal repeatRate = BigDecimal.ONE.subtract(diversityRate);

        aggregateRepository.deleteByAggregationDateAndPolicyVersionAndRecommendationType(
                aggregationDate,
                policyVersion,
                recommendationType
        );
        return aggregateRepository.save(FoodRecommendationQualityAggregate.create(
                aggregationDate,
                policyVersion,
                recommendationType,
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
