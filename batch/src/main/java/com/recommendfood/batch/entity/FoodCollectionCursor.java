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

@Entity
@Table(name = "food_collection_cursors")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FoodCollectionCursor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String category;

    @Column(nullable = false)
    private int nextIndex;

    private FoodCollectionCursor(String category) {
        this.category = category;
        this.nextIndex = 0;
    }

    public static FoodCollectionCursor create(String category) {
        return new FoodCollectionCursor(category);
    }

    public void moveTo(int nextIndex) {
        this.nextIndex = nextIndex;
    }
}
