package com.recommendfood.backend.food.internal;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * 음식 엔티티
 * 
 * @author dongjun Kang
 * @since: 2026-06-25
 */
@Entity
@Table(name = "foods")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Food {

    /**
     * 음식 ID
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * 음식 이름
     */
    @Column(nullable = false, length = 30)
    private String name;

    /**
     * 음식 카테고리
     */
    @Column(nullable = false, length = 100)
    private String category;

    /**
     * 음식 짧은 설명
     */
    @Column(nullable = false, length = 300)
    private String shortDescription;

    /**
     * 음식 설명
     */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    /**
     * 음식 이미지 URL
     */
    @Column(nullable = false, length = 1000)
    private String imageUrl;

    /**
     * 음식 태그
     */
    @ElementCollection
    @CollectionTable(name = "food_tags", joinColumns = @JoinColumn(name = "food_id"))
    @Column(name = "tag", nullable = false, length = 50)
    private List<String> tags = new ArrayList<>();

    /**
     * 음식 레시피 단계
     */
    @ElementCollection
    @CollectionTable(name = "food_recipe_steps", joinColumns = @JoinColumn(name = "food_id"))
    @OrderColumn(name = "step_order")
    @Column(name = "step", nullable = false, columnDefinition = "TEXT")
    private List<String> recipeSteps = new ArrayList<>();

    /**
     * 음식 동영상
     */
    @OneToMany(mappedBy = "food", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<MukbangVideo> videos = new ArrayList<>();
}
