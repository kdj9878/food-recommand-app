package com.recommendfood.backend.searchhistory.internal.records;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * 추천 노출 음식 선택 저장 요청이다.
 *
 * @param eventId 클라이언트가 생성한 멱등 이벤트 식별자
 * @param foodId 선택한 음식 식별자
 * @param position 추천 결과의 0부터 시작하는 노출 위치
 */
public record FoodRecommendationSelectionRecordRequest(
        @NotNull UUID eventId,
        @NotNull @Positive Long foodId,
        @NotNull @PositiveOrZero Integer position
) {
}
