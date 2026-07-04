package com.recommendfood.common.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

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
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 음식 엔티티
 * 
 * @author dongjun Kang
 * @since: 2026-06-25
 */
@Entity
@Table(name = "foods")
@Getter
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
     * 음식 나라
     */
    @Column(nullable = false, length = 20)
    private String country;

    /**
     * 음식 카테고리
     */
    @Column(nullable = false, length = 20)
    private String category;

    /**
     * 음식 짧은 설명
     */
    @Column(name = "short_description", nullable = false, length = 300)
    private String shortDescription;

    /**
     * 음식 설명
     */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    /**
     * 음식 이미지 URL
     */
    @Column(name = "image_url", nullable = false, length = 1000)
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

    private Food(String name, String country, String category) {
        this.name = name;
        this.country = country;
        this.category = category;
        this.shortDescription = name + " 먹방 추천 메뉴";
        this.description = name + " 메뉴입니다.";
        this.imageUrl = "/assets/images/foods/" + imageSlug(name) + ".png";
        this.tags = new ArrayList<>(List.of(country, category, name));
        this.recipeSteps = new ArrayList<>(List.of("수집된 먹방 영상 정보를 확인합니다."));
    }

    public static Food create(String name, String country, String category) {
        return new Food(name, country, category);
    }

    private static String imageSlug(String value) {
        return value.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9가-힣]+", "-")
                .replaceAll("(^-+|-+$)", "");
    }
}
