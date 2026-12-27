package com.recommendfood.backend.food.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class JapaneseRecipePublicationMigrationMySqlIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");

    @TempDir Path migrations;
    DriverManagerDataSource source;
    JdbcTemplate jdbc;
    JsonNode snapshot;
    long existingFoodId;

    @BeforeEach
    void prepareImmutablePublicationSnapshot() throws Exception {
        source = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        var schema = Flyway.configure().dataSource(source).cleanDisabled(false).target("31").load();
        schema.clean();
        schema.migrate();
        jdbc = new JdbcTemplate(source);
        // V31 이전 카탈로그 값과 분리한 고정 게시 원문 스냅샷
        for (String table : List.of("food_ai_recipe_ingredients", "food_ai_recipe_steps", "food_ai_recipes",
                "food_tags", "mukbang_videos", "foods")) {
            jdbc.update("DELETE FROM " + table);
        }
        try (var input = new ClassPathResource("fixtures/japanese-recipe-publication-v44.json").getInputStream()) {
            snapshot = new ObjectMapper().readTree(input);
        }
        for (var item : snapshot) insertSource(item.get("source"));
        jdbc.update("""
                INSERT INTO foods(name,english_name,category,cuisine_type,short_description,description,image_url)
                VALUES ('기존 음식','existing-reviewed-recipe','RICE','KR','기존 요약','기존 설명','image')
                """);
        existingFoodId = foodId("existing-reviewed-recipe");
        insertExistingTranslation(existingFoodId);
        jdbc.update("""
                INSERT INTO food_translations(food_id,locale,name,short_description,description,sort_key,source_hash)
                VALUES (?,'ja','既存の料理','既存の概要','既存の説明','きそん',?)
                """, existingFoodId, "a".repeat(64));
        try (var input = new ClassPathResource("db/migration/V45__publish_remaining_japanese_recipes.sql").getInputStream()) {
            Files.copy(input, migrations.resolve("V45__publish_remaining_japanese_recipes.sql"));
        }
    }

    @Test
    void publishesAllRecipesWithoutChangingSourcesCoreTextOrExistingTranslationAndRunsOnce() {
        var originals = List.of("foods", "food_ai_recipes", "food_ai_recipe_ingredients", "food_ai_recipe_steps",
                "food_translations", "food_search_terms");
        var before = originals.stream().map(this::allRows).toList();
        var existing = existingTranslationRows();
        var flyway = publication();

        assertThat(flyway.migrate().migrationsExecuted).isEqualTo(1);
        assertThat(originals.stream().map(this::allRows).toList()).isEqualTo(before);
        assertThat(existingTranslationRows()).isEqualTo(existing);
        assertThat(snapshot.size()).isEqualTo(144);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM food_ai_recipe_translations", Integer.class)).isEqualTo(145);
        for (var item : snapshot) {
            var expected = item.get("recipe");
            long id = foodId(item.get("source").get("englishName").asText());
            var row = jdbc.queryForMap("SELECT * FROM food_ai_recipe_translations WHERE food_id=? AND locale='ja'", id);
            assertThat(row.get("summary")).isEqualTo(expected.get("summary").asText());
            assertThat(row.get("serving")).isEqualTo(expected.get("serving").asText());
            assertThat(row.get("source_hash")).isEqualTo(expected.get("sourceHash").asText());
            long translationId = ((Number) row.get("id")).longValue();
            var ingredients = jdbc.queryForList("""
                    SELECT ingredient_order,ingredient_name,amount FROM food_ai_recipe_translation_ingredients
                    WHERE translation_id=? ORDER BY ingredient_order
                    """, translationId);
            assertThat(ingredients).hasSize(expected.get("ingredients").size());
            for (int i = 0; i < ingredients.size(); i++) {
                assertThat(((Number) ingredients.get(i).get("ingredient_order")).intValue()).isEqualTo(i);
                assertThat(ingredients.get(i).get("ingredient_name")).isEqualTo(expected.get("ingredients").get(i).get("name").asText());
                assertThat(ingredients.get(i).get("amount")).isEqualTo(expected.get("ingredients").get(i).get("amount").asText());
            }
            var steps = jdbc.queryForList("""
                    SELECT step FROM food_ai_recipe_translation_steps WHERE translation_id=? ORDER BY step_order
                    """, String.class, translationId);
            assertThat(steps).containsExactlyElementsOf(StreamSupport.stream(expected.get("steps").spliterator(), false)
                    .map(JsonNode::asText).toList());
        }
        var translated = allRows("food_ai_recipe_translations");
        assertThat(flyway.migrate().migrationsExecuted).isZero();
        assertThat(allRows("food_ai_recipe_translations")).isEqualTo(translated);
    }

    @ParameterizedTest
    @ValueSource(strings = {"missing-food", "changed-food", "changed-recipe", "existing-translation"})
    void preflightsEverySourceBeforePublishingAnyRecipe(String mutation) {
        long id = foodId(snapshot.get(snapshot.size() - 1).get("source").get("englishName").asText());
        switch (mutation) {
            case "missing-food" -> jdbc.update("UPDATE foods SET english_name='removed-source',name='제외' WHERE id=?", id);
            case "changed-food" -> jdbc.update("UPDATE foods SET description='검수 후 원문 변경' WHERE id=?", id);
            case "changed-recipe" -> jdbc.update("UPDATE food_ai_recipes SET cooking_time_minutes=cooking_time_minutes+1 WHERE food_id=?", id);
            case "existing-translation" -> insertExistingTranslation(id);
            default -> throw new IllegalArgumentException(mutation);
        }
        var before = allRows("food_ai_recipe_translations");
        assertThatThrownBy(() -> publication().migrate()).hasStackTraceContaining("food_manager_guard");
        assertThat(allRows("food_ai_recipe_translations")).isEqualTo(before);
    }

    private Flyway publication() {
        return Flyway.configure().dataSource(source).locations("filesystem:" + migrations.toAbsolutePath())
                .ignoreMigrationPatterns("*:missing").target("45").load();
    }

    private List<Map<String, Object>> allRows(String table) {
        return jdbc.queryForList("SELECT * FROM " + table + " ORDER BY 1,2");
    }

    private List<?> existingTranslationRows() {
        long id = jdbc.queryForObject("SELECT id FROM food_ai_recipe_translations WHERE food_id=?", Long.class, existingFoodId);
        return List.of(jdbc.queryForList("SELECT * FROM food_ai_recipe_translations WHERE id=?", id),
                jdbc.queryForList("SELECT * FROM food_ai_recipe_translation_ingredients WHERE translation_id=?", id),
                jdbc.queryForList("SELECT * FROM food_ai_recipe_translation_steps WHERE translation_id=?", id));
    }

    private long foodId(String slug) {
        return jdbc.queryForObject("SELECT id FROM foods WHERE english_name=?", Long.class, slug);
    }

    private void insertExistingTranslation(long foodId) {
        jdbc.update("""
                INSERT INTO food_ai_recipe_translations(food_id,locale,summary,serving,source_hash)
                VALUES (?,'ja','既存レシピ','1人分',?)
                """, foodId, "a".repeat(64));
        long id = jdbc.queryForObject("SELECT id FROM food_ai_recipe_translations WHERE food_id=?", Long.class, foodId);
        jdbc.update("""
                INSERT INTO food_ai_recipe_translation_ingredients(translation_id,ingredient_order,ingredient_name,amount)
                VALUES (?,0,'ご飯','200g')
                """, id);
        jdbc.update("INSERT INTO food_ai_recipe_translation_steps(translation_id,step_order,step) VALUES (?,0,'混ぜます。')", id);
    }

    private void insertSource(JsonNode food) {
        jdbc.update("""
                INSERT INTO foods(name,english_name,category,cuisine_type,short_description,description,image_url)
                VALUES (?,?,?,?,?,?,?)
                """, food.get("name").asText(), food.get("englishName").asText(), food.get("category").asText(),
                food.get("cuisineType").asText(), food.get("shortDescription").asText(), food.get("description").asText(), "image");
        long id = foodId(food.get("englishName").asText());
        var recipe = food.get("aiRecipe");
        jdbc.update("""
                INSERT INTO food_ai_recipes(food_id,summary,serving,cooking_time_minutes,difficulty,source_type)
                VALUES (?,?,?,?,?,?)
                """, id, recipe.get("summary").asText(), recipe.get("serving").asText(), recipe.get("cookingTimeMinutes").asInt(),
                recipe.get("difficulty").asText(), recipe.get("sourceType").asText());
        long recipeId = jdbc.queryForObject("SELECT id FROM food_ai_recipes WHERE food_id=?", Long.class, id);
        int order = 0;
        for (var ingredient : recipe.get("ingredients")) jdbc.update("""
                INSERT INTO food_ai_recipe_ingredients(recipe_id,ingredient_order,ingredient_name,amount) VALUES (?,?,?,?)
                """, recipeId, order++, ingredient.get("name").asText(), ingredient.get("amount").asText());
        order = 0;
        for (var step : recipe.get("steps")) jdbc.update("INSERT INTO food_ai_recipe_steps(recipe_id,step_order,step) VALUES (?,?,?)", recipeId, order++, step.asText());
    }
}
