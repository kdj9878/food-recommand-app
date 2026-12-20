package com.recommendfood.backend.food.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.recommendfood.backend.common.localization.ContentLanguageUnavailableException;
import com.recommendfood.backend.food.internal.repository.FoodRepository;
import com.recommendfood.backend.food.internal.repository.FoodTranslationRepository;
import com.recommendfood.backend.searchhistory.FoodSearchPreferenceScoreProvider;
import com.recommendfood.common.domain.Food;
import com.recommendfood.common.domain.FoodAiRecipeIngredient;
import com.recommendfood.common.localization.ContentLanguage;
import com.recommendfood.common.localization.RecipeSourceFingerprint;

// 조회 fixture는 V31 스키마 기준으로 독립 구성하며 운영 검수본 게시는 전용 테스트에서 검증
@DataJpaTest(properties = {"spring.flyway.enabled=true", "spring.flyway.target=31", "spring.jpa.hibernate.ddl-auto=validate"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
@Import({com.recommendfood.backend.common.MukbangModerationTestSchema.class,
        FoodService.class, FoodSummaryMapper.class, FoodOptionService.class, JapaneseFoodQueryService.class, FoodTranslationRepository.class,
        JapaneseFoodQueriesMySqlIntegrationTest.TimeConfig.class})
class JapaneseFoodQueriesMySqlIntegrationTest {
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name", MYSQL::getDriverClassName);
    }
    @Autowired DataSource dataSource;
    @Autowired FoodRepository foods;
    @Autowired FoodService service;
    @Autowired FoodOptionService options;
    @Autowired FoodTranslationRepository translations;
    @MockitoBean FoodSearchPreferenceScoreProvider scores;
    @MockitoBean PersonalizedFoodRecommendationProperties properties;
    @MockitoBean PersonalizedFoodRecommendationMetrics metrics;
    JdbcTemplate jdbc;

    @BeforeEach
    void readyCatalog() {
        jdbc = new JdbcTemplate(dataSource);
        jdbc.update("INSERT IGNORE INTO food_tag_options(option_cd,option_name) VALUES ('HOT','뜨거운')");
        jdbc.update("INSERT IGNORE INTO food_category_options(option_cd,option_name) VALUES ('RICE','밥')");
        jdbc.update("INSERT IGNORE INTO food_cuisine_type_options(option_cd,option_name) VALUES ('JP','일식')");
        // 기존 운영 데이터가 없는 신규 테스트 DB에서 V1 baseline 외부의 기본 옵션을 보완하는 fixture
        for (String kind : List.of("cuisine_type", "category")) {
            jdbc.update("INSERT IGNORE INTO food_" + kind + "_options(option_cd,option_name) SELECT DISTINCT "
                    + kind + "," + kind + " FROM foods");
        }
        jdbc.update("""
                INSERT INTO food_translations(food_id,locale,name,short_description,description,sort_key,source_hash)
                SELECT id,'ja',concat('翻訳',id),'概要','説明',concat('sort',id),repeat('a',64) FROM foods
                """);
        for (String kind : List.of("cuisine_type", "category", "tag")) {
            jdbc.update("INSERT INTO food_" + kind + "_option_translations SELECT option_cd,'ja',concat('分類',option_cd),repeat('a',64) FROM food_" + kind + "_options");
        }
    }

    @Test
    void searchesNormalizedAliasesOnceOrdersStablyCapsListAndCountsAll() {
        Food first = addFood("first", "すし", "RICE");
        Food second = addFood("second", "すし", "RICE");
        for (int i=0;i<23;i++) addFood("extra-"+i, "すし", "RICE");
        jdbc.update("INSERT INTO food_search_terms VALUES (?, 'ja', '寿司')", first.getId());
        var list = service.searchFoods("ｽｼ", Set.of("JP"), Set.of("RICE"), Set.of("HOT"), ContentLanguage.JAPANESE);
        assertThat(list).hasSize(20);
        assertThat(list).extracting(item -> item.id()).startsWith(first.getId(), second.getId()).doesNotHaveDuplicates();
        assertThat(service.countSearchFoods("スシ", Set.of("JP"), Set.of("RICE"), Set.of("HOT"), ContentLanguage.JAPANESE)).isEqualTo(25);
        assertThat(service.searchFoods("寿司", null, null, null, ContentLanguage.JAPANESE)).extracting(item -> item.id()).containsExactly(first.getId());
        assertThat(service.searchFoods("すし", Set.of("KR"), null, null, ContentLanguage.JAPANESE)).isEmpty();
        assertThat(service.searchFoods("すし", null, null, Set.of("MISSING"), ContentLanguage.JAPANESE)).isEmpty();
        assertThat(service.countSearchFoods("すし", Set.of("KR"), null, null, ContentLanguage.JAPANESE)).isZero();
    }

    @Test
    void escapesWildcardsAndKeepsOldReviewedCoreAfterSourceChanges() {
        Food literal = addFood("literal", "100%_!", "RICE");
        addFood("other", "100percent", "RICE");
        assertThat(service.searchFoods("%_!", null, null, null, ContentLanguage.JAPANESE)).extracting(item -> item.id()).containsExactly(literal.getId());
        assertThat(service.countSearchFoods("%_!", null, null, null, ContentLanguage.JAPANESE)).isOne();
        var original = service.searchFoods("%_!", null, null, null, ContentLanguage.JAPANESE);
        assertThat(service.japaneseRecommendations(original)).extracting(item -> item.id()).containsExactly(literal.getId());
        assertThatThrownBy(() -> service.japaneseRecommendations(List.of(
                new com.recommendfood.backend.food.internal.records.FoodRecommendationSummary(
                        Long.MAX_VALUE, "JP", "RICE", "missing", "missing", "image"))))
                .isInstanceOf(ContentLanguageUnavailableException.class);
        literal.updateSeedData(literal.getEnglishName(), "JP", "새 한국어 요약", "새 설명", List.of("HOT"));
        foods.flush();
        assertThat(service.getFood(literal.getId(), ContentLanguage.JAPANESE).name()).isEqualTo("日本語literal");
        assertThat(service.getFood(literal.getId(), ContentLanguage.JAPANESE).shortDescription()).isEqualTo("概要");
        assertThat(service.getMukbangVideos(literal.getId(), "latest", 0, 10, ContentLanguage.JAPANESE)).isEmpty();
        assertThat(translations.foods(List.of())).isEmpty();
        assertThat(translations.recipes(List.of())).isEmpty();
    }

    @Test
    void enforcesCompleteCoreAndOptionPublicationWithoutKoreanFallback() {
        Food missing = foods.saveAndFlush(Food.create("누락", "missing-ja", "JP", "RICE", "요약", "설명", List.of("HOT")));
        assertThatThrownBy(() -> service.searchFoods("", null, null, null, ContentLanguage.JAPANESE)).isInstanceOf(ContentLanguageUnavailableException.class);
        assertThatThrownBy(() -> service.countSearchFoods("", null, null, null, ContentLanguage.JAPANESE)).isInstanceOf(ContentLanguageUnavailableException.class);
        assertThatThrownBy(() -> service.getFood(missing.getId(), ContentLanguage.JAPANESE)).isInstanceOf(ContentLanguageUnavailableException.class);
        foods.delete(missing); foods.flush();
        assertThat(options.japaneseSearchOptions().tags()).extracting(item -> item.code()).containsAll(options.tags().stream().map(item -> item.code()).toList());
        assertThat(options.japaneseRecommendationOptions().cuisineTypes()).extracting(item -> item.code()).contains("JP");
        jdbc.update("DELETE FROM food_tag_option_translations WHERE option_cd='HOT'");
        assertThatThrownBy(() -> options.japaneseSearchOptions()).isInstanceOf(ContentLanguageUnavailableException.class);
        jdbc.update("DELETE FROM food_category_option_translations WHERE option_cd='RICE'");
        assertThatThrownBy(() -> options.japaneseRecommendationOptions()).isInstanceOf(ContentLanguageUnavailableException.class);
        jdbc.update("DELETE FROM food_cuisine_type_option_translations WHERE option_cd='JP'");
        assertThatThrownBy(() -> options.japaneseRecommendationOptions()).isInstanceOf(ContentLanguageUnavailableException.class);
    }

    @Test
    void readsCompleteOrderedRecipeAndSuppressesGapsStalenessAndRemovedSource() {
        Food food = addFood("recipe", "ごはん", "RICE");
        food.updateAiRecipe("요약", "2인분", 10, "EASY", "CODEX_JSON", List.of(FoodAiRecipeIngredient.create("밥", "1공기")), List.of("섞기"));
        foods.saveAndFlush(food);
        jdbc.update("INSERT INTO food_ai_recipe_translations(food_id,locale,summary,serving,source_hash) VALUES (?,'ja','概要','2人分',?)", food.getId(), RecipeSourceFingerprint.of(food.getAiRecipe()));
        long id = jdbc.queryForObject("SELECT id FROM food_ai_recipe_translations WHERE food_id=?", Long.class, food.getId());
        assertThat(service.getFood(food.getId(), ContentLanguage.JAPANESE).aiRecipe()).isNull();
        jdbc.update("INSERT INTO food_ai_recipe_translation_ingredients VALUES (?,0,'ご飯','200g')", id);
        jdbc.update("INSERT INTO food_ai_recipe_translation_steps VALUES (?,0,'混ぜる')", id);
        assertThat(service.getFood(food.getId(), ContentLanguage.JAPANESE).aiRecipe().serving()).isEqualTo("2人分");
        jdbc.update("UPDATE food_ai_recipe_translation_steps SET step_order=2 WHERE translation_id=?", id);
        assertThat(service.getFood(food.getId(), ContentLanguage.JAPANESE).aiRecipe()).isNull();
        jdbc.update("UPDATE food_ai_recipe_translation_steps SET step_order=0 WHERE translation_id=?", id);
        jdbc.update("UPDATE food_ai_recipe_translation_ingredients SET ingredient_order=1 WHERE translation_id=?", id);
        assertThat(service.getFood(food.getId(), ContentLanguage.JAPANESE).aiRecipe()).isNull();
        jdbc.update("UPDATE food_ai_recipe_translation_ingredients SET ingredient_order=0 WHERE translation_id=?", id);
        jdbc.update("UPDATE food_ai_recipe_translations SET source_hash=repeat('b',64) WHERE id=?", id);
        assertThat(service.getFood(food.getId(), ContentLanguage.JAPANESE).aiRecipe()).isNull();
        assertThat(service.findFoodsByIds(List.of(food.getId()), ContentLanguage.JAPANESE)).hasSize(1);
        assertThat(service.findFoodsByIds(List.of(), ContentLanguage.JAPANESE)).isEmpty();
        assertThat(service.japaneseRecommendations(List.of())).isEmpty();
        assertThatThrownBy(() -> service.searchFoods("あ".repeat(101), null, null, null, ContentLanguage.JAPANESE)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.searchFoods("İ".repeat(51), null, null, null, ContentLanguage.JAPANESE)).isInstanceOf(IllegalArgumentException.class);
        assertThat(service.searchFoods(null, null, null, null, ContentLanguage.JAPANESE)).isNotEmpty();
        assertThat(service.countSearchFoods(null, null, null, null, ContentLanguage.JAPANESE)).isPositive();
    }

    private Food addFood(String slug, String term, String category) {
        Food food = foods.saveAndFlush(Food.create("원문"+slug, "jp-test-"+slug, "JP", category, "요약", "설명", List.of("HOT")));
        jdbc.update("INSERT INTO food_translations VALUES (?,'ja',?,'概要','説明','すし',repeat('a',64))", food.getId(), "日本語"+slug);
        jdbc.update("INSERT INTO food_search_terms VALUES (?,'ja',?)", food.getId(), term);
        return food;
    }

    @TestConfiguration
    static class TimeConfig {
        @Bean Clock clock() { return Clock.fixed(Instant.parse("2026-12-13T00:00:00Z"), ZoneOffset.UTC); }
    }
}
