package com.recommendfood.backend.searchhistory.internal.application;

import java.math.BigDecimal;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 최근 선택 음식의 경과 구간과 감점값을 정의한다.
 *
 * @param recentThreshold 가장 최근 선택 구간의 상한
 * @param shortTermThreshold 단기 선택 구간의 상한
 * @param longTermThreshold 장기 선택 구간의 상한
 * @param recentPenalty 가장 최근 선택 구간의 감점
 * @param shortTermPenalty 단기 선택 구간의 감점
 * @param longTermPenalty 장기 선택 구간의 감점
 */
@ConfigurationProperties(prefix = "app.search-history.recent-selection-penalty")
public record FoodRecentSelectionPenaltyProperties(
        Duration recentThreshold,
        Duration shortTermThreshold,
        Duration longTermThreshold,
        BigDecimal recentPenalty,
        BigDecimal shortTermPenalty,
        BigDecimal longTermPenalty
) {

    /**
     * 구간이 양수이면서 오름차순이고 감점값이 음수가 아닌지 검증한다.
     *
     * @throws IllegalArgumentException 구간 또는 감점값이 정책 조건을 만족하지 않는 경우
     */
    public FoodRecentSelectionPenaltyProperties {
        requirePositive(recentThreshold, "최근 선택 감점 첫 번째 구간");
        requirePositive(shortTermThreshold, "최근 선택 감점 두 번째 구간");
        requirePositive(longTermThreshold, "최근 선택 감점 세 번째 구간");
        if (recentThreshold.compareTo(shortTermThreshold) >= 0
                || shortTermThreshold.compareTo(longTermThreshold) >= 0) {
            throw new IllegalArgumentException("최근 선택 감점 구간은 오름차순이어야 합니다.");
        }

        requireNonNegative(recentPenalty, "최근 선택 첫 번째 감점");
        requireNonNegative(shortTermPenalty, "최근 선택 두 번째 감점");
        requireNonNegative(longTermPenalty, "최근 선택 세 번째 감점");
        if (recentPenalty.compareTo(shortTermPenalty) < 0
                || shortTermPenalty.compareTo(longTermPenalty) < 0) {
            throw new IllegalArgumentException("최근 선택 감점값은 시간 경과에 따라 증가할 수 없습니다.");
        }
    }

    /**
     * 시간 구간이 존재하며 0보다 큰지 검증한다.
     *
     * @param duration 검증할 시간 구간
     * @param name 예외 메시지에 사용할 설정 이름
     */
    private static void requirePositive(Duration duration, String name) {
        if (duration == null || duration.isZero() || duration.isNegative()) {
            throw new IllegalArgumentException(name + "은 0보다 커야 합니다.");
        }
    }

    /**
     * 감점값이 존재하며 음수가 아닌지 검증한다.
     *
     * @param penalty 검증할 감점값
     * @param name 예외 메시지에 사용할 설정 이름
     */
    private static void requireNonNegative(BigDecimal penalty, String name) {
        if (penalty == null || penalty.signum() < 0) {
            throw new IllegalArgumentException(name + "은 0 이상이어야 합니다.");
        }
    }
}
