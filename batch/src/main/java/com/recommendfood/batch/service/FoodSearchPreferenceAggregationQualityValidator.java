package com.recommendfood.batch.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

import org.springframework.stereotype.Service;

import com.recommendfood.batch.config.FoodSearchPreferenceAggregationProperties;
import com.recommendfood.batch.config.FoodSearchPreferenceAggregationQualityProperties;
import com.recommendfood.batch.config.HistoryUsageConsentBatchProperties;
import com.recommendfood.batch.repository.FoodSearchPreferenceAggregateRepository;
import com.recommendfood.batch.repository.FoodSearchSessionBatchRepository;

import lombok.extern.slf4j.Slf4j;

/**
 * 검색 선호도 집계 Job의 대상 회원과 저장 결과를 비교해 품질을 검증한다.
 */
@Slf4j
@Service
public class FoodSearchPreferenceAggregationQualityValidator {

    private static final int RATIO_SCALE = 4;

    private final FoodSearchSessionBatchRepository sessionRepository;
    private final FoodSearchPreferenceAggregateRepository aggregateRepository;
    private final FoodSearchPreferenceAggregationProperties aggregationProperties;
    private final FoodSearchPreferenceAggregationQualityProperties qualityProperties;
    private final HistoryUsageConsentBatchProperties consentProperties;

    /**
     * 집계 품질 검증기를 생성한다.
     *
     * @param sessionRepository 검색 이력 저장소
     * @param aggregateRepository 집계 결과 저장소
     * @param aggregationProperties 집계 정책 설정
     * @param qualityProperties 품질 기준 설정
     * @param consentProperties 현재 이력 활용 동의 정책 설정
     */
    public FoodSearchPreferenceAggregationQualityValidator(
            FoodSearchSessionBatchRepository sessionRepository,
            FoodSearchPreferenceAggregateRepository aggregateRepository,
            FoodSearchPreferenceAggregationProperties aggregationProperties,
            FoodSearchPreferenceAggregationQualityProperties qualityProperties,
            HistoryUsageConsentBatchProperties consentProperties
    ) {
        this.sessionRepository = sessionRepository;
        this.aggregateRepository = aggregateRepository;
        this.aggregationProperties = aggregationProperties;
        this.qualityProperties = qualityProperties;
        this.consentProperties = consentProperties;
    }

    /**
     * 지정된 계산 시각의 집계 회원 비율과 비정상 점수 존재 여부를 검증한다.
     *
     * @param calculatedAt Job의 공통 계산 기준 시각
     * @return 집계 품질 검증 결과
     * @throws IllegalStateException 품질 위반을 Job 실패로 처리하도록 설정한 경우
     */
    public Result validate(Instant calculatedAt) {
        long targetMemberCount = sessionRepository.countAggregationTargetMembers(
                calculatedAt.minus(aggregationProperties.lookbackPeriod()),
                consentProperties.policyVersion()
        );
        long aggregatedMemberCount = aggregateRepository.countAggregatedMembers(
                aggregationProperties.policyVersion(),
                calculatedAt
        );
        long invalidScoreCount = aggregateRepository.countInvalidScores(
                aggregationProperties.policyVersion(),
                calculatedAt
        );
        BigDecimal coverage = coverage(targetMemberCount, aggregatedMemberCount);
        boolean valid = coverage.compareTo(qualityProperties.minimumMemberCoverage()) >= 0
                && invalidScoreCount == 0;
        Result result = new Result(
                valid,
                targetMemberCount,
                aggregatedMemberCount,
                invalidScoreCount,
                coverage
        );

        if (valid) {
            log.info(
                    "검색 선호도 집계 품질 검증을 통과했습니다. "
                            + "policyVersion={}, targetMemberCount={}, "
                            + "aggregatedMemberCount={}, memberCoverage={}",
                    aggregationProperties.policyVersion(),
                    targetMemberCount,
                    aggregatedMemberCount,
                    coverage
            );
            return result;
        }

        String message = "검색 선호도 집계 품질 기준을 충족하지 못했습니다. "
                + "policyVersion=" + aggregationProperties.policyVersion()
                + ", targetMemberCount=" + targetMemberCount
                + ", aggregatedMemberCount=" + aggregatedMemberCount
                + ", memberCoverage=" + coverage
                + ", invalidScoreCount=" + invalidScoreCount;
        if (qualityProperties.failOnViolation()) {
            throw new IllegalStateException(message);
        }
        log.warn(message);
        return result;
    }

    private BigDecimal coverage(long targetMemberCount, long aggregatedMemberCount) {
        if (targetMemberCount == 0) {
            return BigDecimal.ONE;
        }
        return BigDecimal.valueOf(aggregatedMemberCount)
                .divide(
                        BigDecimal.valueOf(targetMemberCount),
                        RATIO_SCALE,
                        RoundingMode.HALF_UP
                );
    }

    /**
     * 집계 품질 검증 결과다.
     *
     * @param valid 품질 기준 충족 여부
     * @param targetMemberCount 집계 대상 회원 수
     * @param aggregatedMemberCount 결과가 저장된 회원 수
     * @param invalidScoreCount 0 이하 점수 결과 수
     * @param memberCoverage 집계 대상 대비 결과 보유 회원 비율
     */
    public record Result(
            boolean valid,
            long targetMemberCount,
            long aggregatedMemberCount,
            long invalidScoreCount,
            BigDecimal memberCoverage
    ) {
    }
}
