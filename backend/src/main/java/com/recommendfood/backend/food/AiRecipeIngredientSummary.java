package com.recommendfood.backend.food;

/**
 * AI 레시피에 포함되는 재료 한 건의 표시 정보입니다.
 *
 * @param name 재료 이름
 * @param amount 필요한 재료의 양 또는 단위가 포함된 분량
 */
public record AiRecipeIngredientSummary(
        String name,
        String amount
) {
}
