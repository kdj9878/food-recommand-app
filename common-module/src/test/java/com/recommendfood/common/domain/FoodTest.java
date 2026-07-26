package com.recommendfood.common.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FoodTest {

    @DisplayName("음식을 생성할 때 값을 정규화하고 이미지 URL과 중복 없는 태그를 만든다")
    @Test
    void createsFoodWithNormalizedValues() {
        List<String> tags = new ArrayList<>(List.of(" 매운맛 ", "한식", "매운맛"));

        Food food = Food.create(
                " 김치찌개 ",
                " Kimchi Jjigae! ",
                " 한식 ",
                " 찌개 ",
                " 얼큰한 찌개 ",
                " 김치로 끓인 찌개 ",
                tags
        );
        tags.add("야식");

        assertThat(food.getName()).isEqualTo("김치찌개");
        assertThat(food.getEnglishName()).isEqualTo("Kimchi Jjigae!");
        assertThat(food.getCuisineType()).isEqualTo("한식");
        assertThat(food.getCategory()).isEqualTo("찌개");
        assertThat(food.getShortDescription()).isEqualTo("얼큰한 찌개");
        assertThat(food.getDescription()).isEqualTo("김치로 끓인 찌개");
        assertThat(food.getImageUrl()).isEqualTo("/assets/images/foods/kimchi-jjigae.png");
        assertThat(food.getTags()).containsExactly("매운맛", "한식");
    }

    @DisplayName("시드 데이터를 갱신하면 상세 정보와 이미지 URL 및 태그를 교체한다")
    @Test
    void updatesSeedData() {
        Food food = food();

        food.updateSeedData(
                " Spicy Tofu Stew ",
                " 퓨전 ",
                " 새 설명 ",
                " 새 상세 설명 ",
                List.of("매운맛", "매운맛", "두부")
        );

        assertThat(food.getEnglishName()).isEqualTo("Spicy Tofu Stew");
        assertThat(food.getCuisineType()).isEqualTo("퓨전");
        assertThat(food.getShortDescription()).isEqualTo("새 설명");
        assertThat(food.getDescription()).isEqualTo("새 상세 설명");
        assertThat(food.getImageUrl()).isEqualTo("/assets/images/foods/spicy-tofu-stew.png");
        assertThat(food.getTags()).containsExactly("매운맛", "두부");
    }

    @DisplayName("필수 값이나 태그가 비어 있으면 음식을 생성할 수 없다")
    @Test
    void rejectsBlankRequiredValuesAndEmptyTags() {
        assertThatThrownBy(() -> Food.create(
                " ", "Kimchi Stew", "한식", "찌개", "설명", "상세 설명", List.of("한식")
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("name: 값은 비어 있을 수 없습니다.");
        assertThatThrownBy(() -> Food.create(
                "김치찌개", "Kimchi Stew", "한식", "찌개", "설명", "상세 설명", List.of()
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("tags: 하나 이상의 항목이 필요합니다.");
        assertThatThrownBy(() -> Food.create(
                "김치찌개", "Kimchi Stew", "한식", "찌개", "설명", "상세 설명", List.of(" ")
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("tag: 값은 비어 있을 수 없습니다.");
    }

    private Food food() {
        return Food.create(
                "순두부찌개",
                "Sundubu Jjigae",
                "한식",
                "찌개",
                "부드럽고 얼큰한 찌개",
                "순두부로 끓인 찌개",
                List.of("한식", "두부")
        );
    }
}
