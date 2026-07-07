package com.recommendfood.batch.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 음식 컬렉션 데이터를 관리하기 위한 커서를 나타내는 엔티티 클래스.
 *
 * <p>{@code FoodCollectionCursor}는 특정 요리 유형별로 데이터 처리의 위치를
 * 추적하기 위해 사용된다. 주로 데이터 수집 및 처리 시스템에서 활용된다.</p>
 *
 */
@Entity
@Table(name = "food_collection_cursors")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FoodCollectionCursor {

    /**
     * 커서의 고유 식별자.
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * 커서가 추적하는 요리 유형.
     */
    @Column(name = "cuisine_type", nullable = false, unique = true, length = 100)
    private String cuisineType;

    /**
     * 다음으로 처리할 데이터의 인덱스.
     */
    @Column(nullable = false)
    private int nextIndex;

    /**
     * 새로운 {@code FoodCollectionCursor} 인스턴스를 생성한다.
     *
     * @param cuisineType 커서가 추적하는 요리 유형
     */
    private FoodCollectionCursor(String cuisineType) {
        this.cuisineType = cuisineType;
        this.nextIndex = 0;
    }

    /**
     * 새로운 {@code FoodCollectionCursor} 인스턴스를 생성한다.
     *
     * @param cuisineType 커서가 추적하는 요리 유형
     * @return 생성된 {@code FoodCollectionCursor} 인스턴스
     */
    public static FoodCollectionCursor create(String cuisineType) {
        return new FoodCollectionCursor(cuisineType);
    }

    /**
     * 커서의 위치를 이동한다.
     *
     * @param nextIndex 이동할 다음 인덱스
     */
    public void moveTo(int nextIndex) {
        this.nextIndex = nextIndex;
    }
}
