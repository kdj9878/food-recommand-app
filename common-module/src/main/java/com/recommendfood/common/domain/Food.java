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
import jakarta.persistence.UniqueConstraint;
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

    private Food(String name, String country, String category, String shortDescription, String description, List<String> tags) {
        this.name = requireText(name, "name");
        this.country = requireText(country, "country");
        this.category = requireText(category, "category");
        this.shortDescription = requireText(shortDescription, "shortDescription");
        this.description = requireText(description, "description");
        this.imageUrl = "/assets/images/foods/" + imageSlug(name) + ".png";
        this.tags = requireTags(tags);
        this.recipeSteps = new ArrayList<>(List.of("수집된 먹방 영상 정보를 확인합니다."));
    }

    /**
     * 새로운 Food 객체를 생성한다.
     *
     * @param name 음식 이름
     * @param country 음식의 기원을 나타내는 국가 이름
     * @param category 음식의 분류
     * @param shortDescription 음식의 간단한 설명
     * @param description 음식에 대한 상세 설명
     * @param tags 음식과 관련된 태그 목록
     * @return 생성된 Food 객체
     */
    public static Food create(String name, String country, String category, String shortDescription, String description, List<String> tags) {
        return new Food(name, country, category, shortDescription, description, tags);
    }

    /**
     * 시드 파일에서 관리하는 음식 상세 정보를 갱신한다.
     *
     * @param shortDescription 음식의 간단한 설명
     * @param description 음식에 대한 상세 설명
     * @param tags 음식과 관련된 태그 목록
     */
    public void updateSeedData(String shortDescription, String description, List<String> tags) {
        this.shortDescription = requireText(shortDescription, "shortDescription");
        this.description = requireText(description, "description");
        this.tags.clear();
        this.tags.addAll(requireTags(tags));
    }

    /**
     * 주어진 문자열 값이 null이거나 비어있는지 확인한 뒤, 값이 유효할 경우 트림하여 반환한다.
     * 값이 null이거나 공백 문자열인 경우 {@link IllegalArgumentException} 예외를 발생시킨다.
     *
     * @param value 검사할 문자열 값
     * @param fieldName null 또는 비어있는 문자열에 대한 오류 메시지에 사용될 필드 이름
     * @return 트림된 유효한 문자열 값
     * @throws IllegalArgumentException 값이 null이거나 공백 문자열인 경우
     */
    private static String requireText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " must not be blank");
        }
        return value.trim();
    }

    /**
     * 주어진 태그 목록이 유효한지 검증하고, 중복된 태그를 제거하여 반환하는 메서드.
     * 태그 목록이 null이거나 비어 있을 경우 {@link IllegalArgumentException} 예외를 발생시킨다.
     *
     * @param tags 유효성을 검증할 태그 목록
     * @return 중복이 제거되고 정규화된 태그 목록
     * @throws IllegalArgumentException 태그 목록이 null이거나 비어 있는 경우
     */
    private static List<String> requireTags(List<String> tags) {
        if (tags == null || tags.isEmpty()) {
            throw new IllegalArgumentException("tags must not be empty");
        }
        List<String> normalizedTags = tags.stream()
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
     * 슬러그는 문자열을 소문자로 변환하고, 영문 소문자, 숫자, 한글을 제외한
     * 문자들을 대시(-)로 치환하여 형식화한다. 문자열 시작과 끝의 불필요한
     * 대시(-)는 제거한다.
     *
     * @param value 슬러그로 변환할 문자열 값
     * @return 변환된 이미지 슬러그 문자열
     */
    private static String imageSlug(String value) {
        return value.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9가-힣]+", "-")
                .replaceAll("(^-+|-+$)", "");
    }
}
