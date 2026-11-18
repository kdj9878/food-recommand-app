package com.recommendfood.backend.food.internal.domain;

/**
 * 태그 옵션의 관리용 분류. 음식 카테고리와 독립적으로 태그 선택 화면의 묶음을 결정한다.
 */
public enum FoodTagGroup {
    INGREDIENT,
    MEAL_CHARACTERISTICS,
    COOKING_METHOD,
    FLAVOR,
    TEXTURE_TEMPERATURE,
    FOOD_FORM,
    SAUCE,
    DINING_CONTEXT,
    OTHER
}
