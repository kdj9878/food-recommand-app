package com.recommendfood.backend.food.internal.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * FoodTagOption 클래스는 음식 태그 옵션을 정의하는 엔티티다.
 */
@Entity
@Table(name = "food_tag_options")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FoodTagOption extends FoodOption {
}
