package com.recommendfood.batch.config;

import static com.recommendfood.common.utils.ValidationUtils.requirePositive;

import java.math.BigDecimal;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 동일 검색 조건의 반복 기여도 감쇠 설정이다.
 *
 * @param window 반복 검색으로 판단할 이전 동일 조건과의 최대 간격
 * @param rate 반복 횟수마다 이전 기여도에 곱할 감쇠율
 */
@ConfigurationProperties(prefix = "food-search.preference-aggregation.repeat-decay")
public record FoodSearchRepeatDecayProperties(
        Duration window,
        BigDecimal rate
) {

    public FoodSearchRepeatDecayProperties {
        requirePositive(window, "반복 검색 감쇠 시간 창");
        requirePositive(rate, "반복 검색 감쇠율");
        if (rate.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("반복 검색 감쇠율은 1 이하여야 합니다.");
        }
    }
}
