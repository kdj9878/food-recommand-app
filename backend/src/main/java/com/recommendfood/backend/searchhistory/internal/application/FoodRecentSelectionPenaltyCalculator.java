package com.recommendfood.backend.searchhistory.internal.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.stereotype.Component;

/**
 * 음식의 마지막 선택 시각을 기준으로 반복 추천 방지 감점을 계산한다.
 */
@Component
public class FoodRecentSelectionPenaltyCalculator {

    /**
     * 선택 이력이 없거나 장기 구간을 지난 경우의 감점이다.
     */
    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final FoodRecentSelectionPenaltyProperties properties;
    private final Clock clock;

    /**
     * 최근 선택 음식 감점 계산기를 생성한다.
     *
     * @param properties 감점 구간 및 점수 설정
     * @param clock 계산 기준 시각을 제공하는 시계
     */
    public FoodRecentSelectionPenaltyCalculator(
            FoodRecentSelectionPenaltyProperties properties,
            Clock clock
    ) {
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * 마지막 선택 후 경과 시간에 해당하는 감점을 반환한다.
     *
     * <p>미래 선택 시각은 현재 선택과 동일하게 경과 시간을 0으로 보정한다. 각 구간의
     * 상한 시각은 해당 구간에 포함한다.</p>
     *
     * @param lastSelectedAt 마지막 음식 선택 시각, 선택 이력이 없으면 {@code null}
     * @return 최근 선택에 따른 감점
     */
    public BigDecimal calculate(Instant lastSelectedAt) {
        if (lastSelectedAt == null) {
            return ZERO;
        }

        Duration elapsed = Duration.between(lastSelectedAt, clock.instant());
        if (elapsed.isNegative()) {
            elapsed = Duration.ZERO;
        }
        if (elapsed.compareTo(properties.recentThreshold()) <= 0) {
            return properties.recentPenalty();
        }
        if (elapsed.compareTo(properties.shortTermThreshold()) <= 0) {
            return properties.shortTermPenalty();
        }
        if (elapsed.compareTo(properties.longTermThreshold()) <= 0) {
            return properties.longTermPenalty();
        }
        return ZERO;
    }
}
