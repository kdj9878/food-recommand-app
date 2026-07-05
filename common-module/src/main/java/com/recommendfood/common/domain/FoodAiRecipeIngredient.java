package com.recommendfood.common.domain;

import static com.recommendfood.common.utils.TextUtils.requireText;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * AI 레시피에 필요한 재료와 양
 */
@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FoodAiRecipeIngredient {

    /**
     * 재료 이름
     */
    @Column(name = "ingredient_name", nullable = false, length = 100)
    private String name;

    /**
     * 양
     */
    @Column(name = "amount", nullable = false, length = 100)
    private String amount;

    private FoodAiRecipeIngredient(String name, String amount) {
        this.name = requireText(name, "ingredientName");
        this.amount = requireText(amount, "ingredientAmount");
    }

    /**
     * 재료 이름과 양을 바탕으로 새로운 FoodAiRecipeIngredient 객체를 생성한다.
     *
     * @param name 재료 이름, 필수 값이며 공백일 수 없음
     * @param amount 재료의 양, 필수 값이며 공백일 수 없음
     * @return 생성된 FoodAiRecipeIngredient 객체
     * @throws IllegalArgumentException name 또는 amount가 null이거나 공백일 경우 발생
     */
    public static FoodAiRecipeIngredient create(String name, String amount) {
        return new FoodAiRecipeIngredient(name, amount);
    }
}
