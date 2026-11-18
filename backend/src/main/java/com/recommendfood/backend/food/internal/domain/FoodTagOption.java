package com.recommendfood.backend.food.internal.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Column;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * FoodTagOption 클래스는 음식 태그 옵션을 정의하는 엔티티다.
 */
@Entity
@Table(name = "food_tag_options")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
public class FoodTagOption extends FoodOption {

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "group_code", nullable = false, length = 32)
    private FoodTagGroup groupCode = FoodTagGroup.OTHER;
}
