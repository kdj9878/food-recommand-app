package com.recommendfood.backend.food.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * FoodOption 클래스는 음식 옵션을 관리하기 위한 추상 클래스다.
 * `@MappedSuperclass`로 선언되어 있어 상속받는 엔티티 클래스가 데이터베이스 테이블에 매핑될 때
 * 해당 클래스의 필드들이 테이블 컬럼으로 포함된다.
 *
 * <p>이 클래스는 음식의 특정 옵션(예: 요리 유형이나 카테고리)과 관련된 공통 속성을 정의한다.
 */
@Getter
@MappedSuperclass
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public abstract class FoodOption {
    
    /**
     * 옵션 코드
     */
    @Id
    @Column(name = "option_cd", nullable = false, length = 20, unique = true)
    private String optionCd;

    /**
     * 옵션 이름
     */
    @Column(name = "option_name", nullable = false, length = 20)
    private String optionName;
}
