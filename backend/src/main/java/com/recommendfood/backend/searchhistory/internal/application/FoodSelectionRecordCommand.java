package com.recommendfood.backend.searchhistory.internal.application;

import java.util.UUID;

/**
 * 확정 검색 결과의 음식 선택 저장 명령이다.
 *
 * @param eventId 클라이언트가 생성한 멱등 이벤트 식별자
 * @param foodId 선택한 음식 식별자
 * @param position 검색 결과의 0부터 시작하는 노출 위치
 */
public record FoodSelectionRecordCommand(UUID eventId, long foodId, int position) {
}
