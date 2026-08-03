package com.recommendfood.common.domain.searchhistory;

/**
 * 추천 품질을 구분하는 추천 처리 유형
 */
public enum FoodRecommendationType {
    /** 회원 이력을 사용하지 않은 공통 추천 */
    COMMON,
    /** 동의 회원의 이력을 사용한 개인화 추천 */
    PERSONALIZED
}
