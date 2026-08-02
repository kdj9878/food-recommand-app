package com.recommendfood.backend.food;

import java.util.List;

/**
 * 음식 상세 화면에 제공할 AI 레시피 요약입니다.
 *
 * @param summary 레시피에 대한 짧은 소개
 * @param serving 조리 분량 또는 제공 인원
 * @param cookingTimeMinutes 예상 조리 시간(분)
 * @param difficulty 조리 난이도
 * @param sourceType 레시피 생성 또는 수집 출처 유형
 * @param ingredients 순서를 유지한 재료 목록
 * @param steps 순서를 유지한 조리 단계 목록
 */
public record AiRecipeSummary(
        String summary,
        String serving,
        int cookingTimeMinutes,
        String difficulty,
        String sourceType,
        List<AiRecipeIngredientSummary> ingredients,
        List<String> steps
) {
}
