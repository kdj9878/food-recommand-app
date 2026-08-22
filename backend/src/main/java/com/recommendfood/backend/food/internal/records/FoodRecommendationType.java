package com.recommendfood.backend.food.internal.records;

/**
 * 회원 인증과 이력 활용 동의에 따라 결정된 추천 처리 유형
 */
public enum FoodRecommendationType {
    /** 인증 정보가 없어 제공한 공통 추천 */
    COMMON_UNAUTHENTICATED,

    /** 이력 활용에 동의하지 않은 회원에게 제공한 공통 추천 */
    COMMON_NO_CONSENT,

    /** 유효한 이력 활용 동의를 기반으로 제공한 개인화 추천 */
    PERSONALIZED
}
