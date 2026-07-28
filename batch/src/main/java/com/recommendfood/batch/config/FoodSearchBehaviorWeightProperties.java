package com.recommendfood.batch.config;

import static com.recommendfood.common.utils.ValidationUtils.requirePositive;

import java.math.BigDecimal;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 검색 선호도 집계에 반영할 음식 선택 행동 가중치다.
 *
 * @param searchSelectionWeight 확정 검색 결과 선택의 기본 점수
 * @param recommendationSelectionWeight 개인화 추천 결과 선택의 기본 점수
 */
@ConfigurationProperties(prefix = "food-search.preference-aggregation.behavior-weight")
public record FoodSearchBehaviorWeightProperties(
        BigDecimal searchSelectionWeight,
        BigDecimal recommendationSelectionWeight
) {

    public FoodSearchBehaviorWeightProperties {
        requirePositive(searchSelectionWeight, "검색 결과 선택 행동 점수");
        requirePositive(recommendationSelectionWeight, "추천 결과 선택 행동 점수");
    }
}
