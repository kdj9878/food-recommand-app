package com.recommendfood.backend.searchhistory.internal.application;

import java.util.Set;

/**
 * 확정 검색 저장에 필요한 검색 조건과 결과 수이다.
 *
 * @param query 사용자가 입력한 검색어
 * @param cuisineTypeCodes 선택한 요리 유형 코드
 * @param categoryCodes 선택한 카테고리 코드
 * @param tagCodes 선택한 태그 코드
 * @param resultCount 검색 결과 개수
 */
public record FoodSearchRecordCommand(
        String query,
        Set<String> cuisineTypeCodes,
        Set<String> categoryCodes,
        Set<String> tagCodes,
        int resultCount
) {
}
