package com.recommendfood.backend.food.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import com.recommendfood.common.domain.Food;

import jakarta.persistence.PersistenceUnitUtil;

@DataJpaTest
class FoodRepositoryTest {

    @Autowired
    FoodRepository repository;

    @Autowired
    TestEntityManager entityManager;

    Food korean;
    Food japaneseNoodle;
    Food japaneseRice;

    @Test
    void returnsAllMatchesBeyondTwentyAndRequiresEverySelectedTag() {
        japaneseNoodle.getTags().add("HOT");
        repository.save(japaneseNoodle);
        for (int i = 0; i < 22; i++) {
            repository.save(food("추가 국수 " + i, "extra-" + i, "JP", "NOODLE", "SPICY"));
        }
        repository.flush();
        var unused = List.of("__UNUSED__");
        assertThat(repository.countSearchFoods("", unused, 0, unused, 0, unused, 0)).isEqualTo(25);
        assertThat(repository.searchFoods("", unused, 0, unused, 0, unused, 0,
                org.springframework.data.domain.Pageable.unpaged())).hasSize(25);
        assertThat(repository.countSearchFoods("", List.of("JP", "KR"), 2,
                List.of("NOODLE"), 1, List.of("SPICY"), 1)).isEqualTo(23);
        assertThat(repository.countSearchFoods("", List.of("JP"), 1,
                List.of("NOODLE"), 1, List.of("SPICY", "HOT"), 2)).isEqualTo(1);
        assertThat(repository.countSearchFoods("라멘", unused, 0, unused, 0, unused, 0)).isEqualTo(1);
        assertThat(repository.countSearchFoods("없는음식", unused, 0, unused, 0, unused, 0)).isZero();
        assertThat(repository.countSearchFoods("", List.of("KR"), 1,
                List.of("NOODLE"), 1, unused, 0)).isZero();
    }

    @BeforeEach
    void setUp() {
        korean = repository.save(food("비빔밥", "bibimbap", "KR", "RICE", "MILD"));
        japaneseNoodle = repository.save(
                food("라멘", "ramen", "JP", "NOODLE", "SPICY")
        );
        japaneseRice = repository.save(
                food("규동", "gyudon", "JP", "RICE", "MILD")
        );
        repository.flush();
        entityManager.clear();
    }

    @DisplayName("ID 정렬 결과에서 지정한 구간의 개인화 후보 ID를 조회한다")
    @Test
    void findsCandidateIdWindowWithoutRandomSort() {
        List<String> noCuisineType = List.of("__NO_CUISINE_TYPE_FILTER__");
        List<String> noCategory = List.of("__NO_CATEGORY_FILTER__");

        assertThat(repository.countPersonalizedCandidates(
                noCuisineType, 0, noCategory, 0
        )).isEqualTo(3);
        assertThat(repository.findPersonalizedCandidateIds(
                noCuisineType, 0, noCategory, 0, 2, 1
        )).containsExactly(japaneseNoodle.getId(), japaneseRice.getId());
    }

    @DisplayName("요리 유형과 카테고리 필터를 후보 개수와 ID 조회에 동일하게 적용한다")
    @Test
    void appliesCandidateFiltersConsistently() {
        assertThat(repository.countPersonalizedCandidates(
                List.of("JP"),
                1,
                List.of("NOODLE"),
                1
        )).isEqualTo(1);
        assertThat(repository.findPersonalizedCandidateIds(
                List.of("JP"),
                1,
                List.of("NOODLE"),
                1,
                5,
                0
        )).containsExactly(japaneseNoodle.getId());
    }

    @DisplayName("선택한 후보 음식의 태그를 한 번의 fetch join으로 초기화한다")
    @Test
    void fetchesCandidateTagsTogether() {
        List<Food> candidates = repository.findAllPersonalizedCandidatesByIdIn(
                List.of(korean.getId(), japaneseNoodle.getId())
        );
        PersistenceUnitUtil persistenceUnitUtil =
                entityManager.getEntityManager()
                        .getEntityManagerFactory()
                        .getPersistenceUnitUtil();

        assertThat(candidates).hasSize(2);
        assertThat(candidates)
                .allSatisfy(candidate ->
                        assertThat(persistenceUnitUtil.isLoaded(candidate, "tags")).isTrue()
                );
        assertThat(candidates)
                .filteredOn(candidate -> candidate.getId().equals(japaneseNoodle.getId()))
                .singleElement()
                .extracting(Food::getTags)
                .satisfies(tags ->
                        assertThat(tags).containsExactly("SPICY")
                );
    }

    private Food food(
            String name,
            String englishName,
            String cuisineType,
            String category,
            String tag
    ) {
        return Food.create(
                name,
                englishName,
                cuisineType,
                category,
                name + " 설명",
                name + " 상세 설명",
                List.of(tag)
        );
    }
}
