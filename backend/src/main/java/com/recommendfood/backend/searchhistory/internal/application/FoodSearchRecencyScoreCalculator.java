package com.recommendfood.backend.searchhistory.internal.application;

import static java.util.Objects.requireNonNull;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

import org.springframework.stereotype.Component;

import com.recommendfood.backend.searchhistory.internal.domain.FoodSearchPreferenceType;

/**
 * 설정된 검색 조건 기본 점수와 반감기를 사용해 검색 한 건의 기여 점수를 계산한다.
 *
 * <p>검색 시각이 계산 기준 시각보다 미래이면 경과 시간을 0으로 보정한다. 검색 이력
 * 점수 조회 기간을 초과한 검색은 점수에 반영하지 않는다.</p>
 */
@Component
public class FoodSearchRecencyScoreCalculator {

    /**
     * 조건별 기본 점수, 반감기 및 조회 기간 설정.
     */
    private final FoodSearchScoringProperties properties;

    /**
     * 검색 이력 점수 설정을 사용하는 계산기를 생성한다.
     *
     * @param properties 검증이 완료된 검색 이력 점수 설정
     * @throws NullPointerException 검색 이력 점수 설정이 없는 경우
     */
    public FoodSearchRecencyScoreCalculator(FoodSearchScoringProperties properties) {
        this.properties = requireNonNull(properties, "검색 이력 점수 설정이 필요합니다.");
    }

    /**
     * 검색 조건 하나가 점수 계산 기준 시각에 기여하는 점수를 계산한다.
     *
     * <p>계산 중간값은 반올림하지 않는다. 반환된 {@link BigDecimal}의 반올림과 표시
     * 자릿수 결정은 집계 결과를 저장하거나 외부에 표시하는 단계에서 수행한다.</p>
     *
     * @param preferenceType 검색 조건 종류
     * @param searchedAt 검색이 확정된 서버 시각
     * @param calculatedAt 점수를 계산하는 기준 시각
     * @return 기본 점수와 최근성 가중치를 곱한 기여 점수. 조회 기간 초과 이력은 {@code 0}
     * @throws NullPointerException 검색 조건 종류나 시각이 없는 경우
     */
    public BigDecimal calculateContribution(
            FoodSearchPreferenceType preferenceType,
            Instant searchedAt,
            Instant calculatedAt
    ) {
        FoodSearchPreferenceType requiredType =
                requireNonNull(preferenceType, "검색 선호 조건 종류가 필요합니다.");
        Instant requiredSearchedAt = requireNonNull(searchedAt, "검색 시각이 필요합니다.");
        Instant requiredCalculatedAt = requireNonNull(calculatedAt, "점수 계산 기준 시각이 필요합니다.");

        Duration elapsed = Duration.between(requiredSearchedAt, requiredCalculatedAt);
        if (elapsed.isNegative()) {
            elapsed = Duration.ZERO;
        }
        if (elapsed.compareTo(properties.lookbackPeriod()) > 0) {
            return BigDecimal.ZERO;
        }

        double elapsedSeconds = seconds(elapsed);
        double halfLifeSeconds = seconds(properties.halfLife());
        double recencyWeight = Math.pow(0.5, elapsedSeconds / halfLifeSeconds);
        return baseScore(requiredType).multiply(BigDecimal.valueOf(recencyWeight));
    }

    /**
     * 검색 조건 종류에 대응하는 설정상의 기본 점수를 반환한다.
     *
     * @param preferenceType 검색 조건 종류
     * @return 조건 종류별 기본 점수
     */
    private BigDecimal baseScore(FoodSearchPreferenceType preferenceType) {
        return switch (preferenceType) {
            case FOOD -> properties.foodBaseScore();
            case CUISINE_TYPE -> properties.cuisineTypeBaseScore();
            case CATEGORY -> properties.categoryBaseScore();
            case TAG -> properties.tagBaseScore();
        };
    }

    /**
     * 나노초 정밀도를 유지하면서 기간을 초 단위 실수로 변환한다.
     *
     * @param duration 변환할 기간
     * @return 초 단위 기간
     */
    private double seconds(Duration duration) {
        return duration.getSeconds() + duration.getNano() / 1_000_000_000.0;
    }
}
