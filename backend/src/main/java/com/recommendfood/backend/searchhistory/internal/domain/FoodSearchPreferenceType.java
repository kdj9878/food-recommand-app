package com.recommendfood.backend.searchhistory.internal.domain;

/**
 * 검색 이력에서 집계하는 회원 선호 조건의 종류이다.
 */
public enum FoodSearchPreferenceType {

    /**
     * 정규화된 검색어와 직접 매핑된 음식.
     */
    FOOD,

    /**
     * 음식의 요리 유형.
     */
    CUISINE_TYPE,

    /**
     * 음식 카테고리.
     */
    CATEGORY,

    /**
     * 음식 태그.
     */
    TAG
}
