package com.recommendfood.backend.food.internal.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * FoodCuisineTypeOption 클래스는 음식의 요리 유형 옵션을 정의하는 엔티티다.
 * 이 클래스는 {@link FoodOption} 클래스를 상속받아 공통 필드를 포함하며,
 * 음식의 요리 유형과 관련된 구체적인 옵션 데이터를 관리하기 위해 사용된다.
 */
@Entity
@Table(name = "food_cuisine_type_options")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FoodCuisineTypeOption extends FoodOption {
}
