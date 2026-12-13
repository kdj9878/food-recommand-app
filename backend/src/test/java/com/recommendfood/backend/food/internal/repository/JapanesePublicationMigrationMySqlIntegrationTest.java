package com.recommendfood.backend.food.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.init.ScriptStatementFailedException;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class JapanesePublicationMigrationMySqlIntegrationTest {
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");
    DriverManagerDataSource source;
    JdbcTemplate jdbc;

    @BeforeEach
    void prepareReviewedSourceSnapshot() throws Exception {
        source = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        var flyway = Flyway.configure().dataSource(source).cleanDisabled(false).target("31").load();
        flyway.clean();
        flyway.migrate();
        jdbc = new JdbcTemplate(source);
        // 13d5667f의 한국어 시드와 V32 검수 당시 옵션명으로 고정한 게시 전 데이터
        JsonNode snapshot;
        try (var input = new ClassPathResource("fixtures/japanese-publication-v31.json").getInputStream()) {
            snapshot = new ObjectMapper().readTree(input);
        }
        new TransactionTemplate(new DataSourceTransactionManager(source)).executeWithoutResult(status -> insertSnapshot(snapshot));
    }

    private void insertSnapshot(JsonNode snapshot) {
        for (String table : new String[] {"food_ai_recipe_ingredients", "food_ai_recipe_steps", "food_ai_recipes", "food_tags", "mukbang_videos", "foods"}) {
            jdbc.update("DELETE FROM " + table);
        }
        for (var option : snapshot.get("options")) {
            jdbc.update("INSERT INTO food_" + option.get("kind").asText() + "_options(option_cd,option_name) VALUES (?,?) "
                    + "ON DUPLICATE KEY UPDATE option_name=VALUES(option_name)", option.get("code").asText(), option.get("name").asText());
        }
        for (var food : snapshot.get("foods")) {
            String slug = food.get("englishName").asText();
            jdbc.update("""
                    INSERT INTO foods(name,english_name,category,cuisine_type,short_description,description,image_url)
                    VALUES (?,?,?,?,?,?,?)
                    """, food.get("name").asText(), slug, food.get("category").asText(), food.get("cuisineType").asText(),
                    food.get("shortDescription").asText(), food.get("description").asText(), "/assets/images/foods/" + slug + ".png");
            long id = jdbc.queryForObject("SELECT id FROM foods WHERE english_name=?", Long.class, slug);
            for (var tag : food.get("tags")) jdbc.update("INSERT INTO food_tags VALUES (?,?)", id, tag.asText());
            var recipe = food.get("aiRecipe");
            if (recipe == null || recipe.isNull()) continue;
            jdbc.update("""
                    INSERT INTO food_ai_recipes(food_id,summary,serving,cooking_time_minutes,difficulty,source_type)
                    VALUES (?,?,?,?,?,?)
                    """, id, recipe.get("summary").asText(), recipe.get("serving").asText(), recipe.get("cookingTimeMinutes").asInt(),
                    recipe.get("difficulty").asText(), recipe.get("sourceType").asText());
            long recipeId = jdbc.queryForObject("SELECT id FROM food_ai_recipes WHERE food_id=?", Long.class, id);
            int order = 0;
            for (var ingredient : recipe.get("ingredients")) {
                jdbc.update("INSERT INTO food_ai_recipe_ingredients(recipe_id,ingredient_order,ingredient_name,amount) VALUES (?,?,?,?)",
                        recipeId, order++, ingredient.get("name").asText(), ingredient.get("amount").asText());
            }
            order = 0;
            for (var step : recipe.get("steps")) jdbc.update("INSERT INTO food_ai_recipe_steps(recipe_id,step_order,step) VALUES (?,?,?)", recipeId, order++, step.asText());
        }
    }

    @Test
    void publishesV32AndV33WithStableIdsCompleteTranslationsAndNewFoods() {
        Map<String, Long> ids = new LinkedHashMap<>();
        jdbc.query("SELECT english_name,id FROM foods", rs -> { ids.put(rs.getString(1), rs.getLong(2)); });
        var flyway = Flyway.configure().dataSource(source).target("33").load();
        assertThat(flyway.migrate().migrationsExecuted).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM foods", Integer.class)).isEqualTo(152);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM food_translations WHERE locale='ja'", Integer.class)).isEqualTo(152);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM foods f LEFT JOIN food_search_terms t ON t.food_id=f.id AND t.locale='ja'
                WHERE t.food_id IS NULL
                """, Integer.class)).isZero();
        for (var entry : ids.entrySet()) {
            assertThat(jdbc.queryForObject("SELECT id FROM foods WHERE english_name=?", Long.class, entry.getKey())).isEqualTo(entry.getValue());
        }
        assertThat(jdbc.queryForObject("SELECT category FROM foods WHERE english_name='karaage'", String.class)).isEqualTo("SEAFOOD");
        assertThat(jdbc.queryForObject("SELECT t.name FROM food_translations t JOIN foods f ON f.id=t.food_id WHERE f.english_name='guacamole'", String.class))
                .isEqualTo("ワカモレ");
        assertThat(flyway.migrate().migrationsExecuted).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"missing-option", "changed-option", "changed-food"})
    void rejectsUnreviewedSourceWithoutPublishingPartialTranslations(String mutation) throws Exception {
        switch (mutation) {
            case "missing-option" -> jdbc.update("DELETE FROM food_category_options WHERE option_cd='APPETIZER'");
            case "changed-food" -> jdbc.update("UPDATE foods SET description='검수 후 변경' WHERE english_name='bibimbap'");
            case "changed-option" -> jdbc.update("UPDATE food_category_options SET option_name='검수 후 변경' WHERE option_cd='APPETIZER'");
            default -> throw new IllegalArgumentException(mutation);
        }
        var before = jdbc.queryForList("SELECT * FROM foods ORDER BY id");
        try (var connection = source.getConnection()) {
            connection.setAutoCommit(false);
            assertThatThrownBy(() -> {
                try {
                    ScriptUtils.executeSqlScript(connection, new EncodedResource(new ClassPathResource(
                            "db/migration/V32__manage_food_catalog.sql"), StandardCharsets.UTF_8));
                } finally {
                    connection.rollback();
                }
            }).isInstanceOf(ScriptStatementFailedException.class).hasStackTraceContaining("food_manager_guard");
        }
        assertThat(jdbc.queryForList("SELECT * FROM foods ORDER BY id")).isEqualTo(before);
        for (String table : new String[] {"food_translations", "food_search_terms", "food_ai_recipe_translations",
                "food_category_option_translations", "food_cuisine_type_option_translations", "food_tag_option_translations"}) {
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class)).isZero();
        }
    }
}
