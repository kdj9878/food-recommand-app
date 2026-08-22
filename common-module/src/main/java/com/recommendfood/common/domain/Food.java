package com.recommendfood.common.domain;

import static com.recommendfood.common.utils.TextUtils.requireText;
import static com.recommendfood.common.utils.ValidationUtils.requireNotEmpty;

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
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 음식 엔티티
 * 
 * @author dongjun Kang
 * @since 2026-06-25
 */
@Entity
@Table(
        name = "foods",
        indexes = {
                @Index(
                        name = "idx_food_cuisine_type_id",
                        columnList = "cuisine_type, id"
                ),
                @Index(
                        name = "idx_food_category_id",
                        columnList = "category, id"
                ),
                @Index(
                        name = "idx_food_cuisine_type_category_id",
                        columnList = "cuisine_type, category, id"
                )
        }
)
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
     * URL 경로와 이미지 파일명에 사용할 음식 영문 이름
     */
    @Column(name = "english_name", unique = true, length = 80)
    private String englishName;

    /**
     * 음식 요리 유형
     */
    @Column(name = "cuisine_type", nullable = false, length = 20)
    private String cuisineType;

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
    @CollectionTable(
            name = "food_tags",
            joinColumns = @JoinColumn(name = "food_id"),
            uniqueConstraints = @UniqueConstraint(
                    name = "uk_food_tags_food_id_tag",
                    columnNames = {"food_id", "tag"}
            )
    )
    @Column(name = "tag", nullable = false, length = 50)
    private List<String> tags = new ArrayList<>();

    /**
     * AI 레시피
     */
    @OneToOne(mappedBy = "food", cascade = CascadeType.ALL, orphanRemoval = true)
    private FoodAiRecipe aiRecipe;

    /**
     * 음식 동영상
     */
    @OneToMany(mappedBy = "food", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<MukbangVideo> videos = new ArrayList<>();

    private Food(String name, String englishName, String cuisineType, String category, String shortDescription, String description, List<String> tags) {
        this.name = requireText(name, "name");
        this.englishName = requireText(englishName, "englishName");
        this.cuisineType = requireText(cuisineType, "cuisineType");
        this.category = requireText(category, "category");
        this.shortDescription = requireText(shortDescription, "shortDescription");
        this.description = requireText(description, "description");
        this.imageUrl = "/assets/images/foods/" + imageSlug(englishName) + ".png";
        this.tags = requireTags(tags);
    }

    /**
     * 새로운 Food 객체를 생성한다.
     *
     * @param name 음식 이름
     * @param englishName URL 경로와 이미지 파일명에 사용할 음식 영문 이름
     * @param cuisineType 음식의 요리 유형
     * @param category 음식의 분류
     * @param shortDescription 음식의 간단한 설명
     * @param description 음식에 대한 상세 설명
     * @param tags 음식과 관련된 태그 목록
     * @return 생성된 Food 객체
     */
    public static Food create(String name, String englishName, String cuisineType, String category, String shortDescription, String description, List<String> tags) {
        return new Food(name, englishName, cuisineType, category, shortDescription, description, tags);
    }

    /**
     * 시드 파일에서 관리하는 음식 상세 정보를 갱신한다.
     *
     * @param englishName URL 경로와 이미지 파일명에 사용할 음식 영문 이름
     * @param cuisineType 음식의 요리 유형
     * @param shortDescription 음식의 간단한 설명
     * @param description 음식에 대한 상세 설명
     * @param tags 음식과 관련된 태그 목록
     */
    public void updateSeedData(String englishName, String cuisineType, String shortDescription, String description, List<String> tags) {
        this.englishName = requireText(englishName, "englishName");
        this.cuisineType = requireText(cuisineType, "cuisineType");
        this.shortDescription = requireText(shortDescription, "shortDescription");
        this.description = requireText(description, "description");
        this.imageUrl = "/assets/images/foods/" + imageSlug(englishName) + ".png";
        this.tags.clear();
        this.tags.addAll(requireTags(tags));
    }

    /**
     * AI 레시피 데이터를 업데이트하거나, AI 레시피가 없는 경우 생성한다.
     *
     * @param summary 레시피 요약 정보
     * @param serving 제공 인원 수
     * @param cookingTimeMinutes 요리 시간(분 단위)
     * @param difficulty 요리 난이도
     * @param sourceType 레시피 출처 타입
     * @param ingredients 레시피 재료와 양 목록
     * @param steps 조리 과정 단계 목록
     */
    public void updateAiRecipe(
            String summary,
            String serving,
            int cookingTimeMinutes,
            String difficulty,
            String sourceType,
            List<FoodAiRecipeIngredient> ingredients,
            List<String> steps
    ) {
        if (this.aiRecipe == null) {
            this.aiRecipe = FoodAiRecipe.create(
                    this,
                    summary,
                    serving,
                    cookingTimeMinutes,
                    difficulty,
                    sourceType,
                    ingredients,
                    steps
            );
            return;
        }
        this.aiRecipe.update(summary, serving, cookingTimeMinutes, difficulty, sourceType, ingredients, steps);
    }

    /**
     * 태그 목록과 각 태그의 텍스트를 검증하고 중복을 제거한 복사본을 반환한다.
     *
     * @param tags 유효성을 검증할 태그 목록
     * @return 중복이 제거되고 정규화된 태그 목록
     * @throws IllegalArgumentException 목록이 {@code null} 또는 비어 있거나 태그가 공백 문자열인 경우
     */
    private static List<String> requireTags(List<String> tags) {
        List<String> normalizedTags = requireNotEmpty(tags, "tags").stream()
                .map(tag -> requireText(tag, "tag"))
                .distinct()
                .toList();
        if (normalizedTags.isEmpty()) {
            throw new IllegalArgumentException("tags must not be empty");
        }
        return new ArrayList<>(normalizedTags);
    }

    /**
     * 주어진 문자열을 기반으로 이미지 파일명에 사용할 슬러그(slug)를 생성한다.
     * 슬러그는 문자열을 소문자로 변환하고, 영문 소문자와 숫자를 제외한
     * 문자들을 대시(-)로 치환하여 형식화한다. 문자열 시작과 끝의 불필요한
     * 대시(-)는 제거한다.
     *
     * @param value 슬러그로 변환할 문자열 값
     * @return 변환된 이미지 슬러그 문자열
     */
    private static String imageSlug(String value) {
        return value.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-+|-+$)", "");
    }
}
