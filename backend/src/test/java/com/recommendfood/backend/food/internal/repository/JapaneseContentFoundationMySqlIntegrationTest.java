package com.recommendfood.backend.food.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.recommendfood.common.domain.Food;
import com.recommendfood.common.domain.searchhistory.FoodSearchSession;

@Testcontainers(disabledWithoutDocker = true)
class JapaneseContentFoundationMySqlIntegrationTest {
    private static final String HASH = "a".repeat(64);
    private static final String SESSION_ID = "11111111111111111111111111111111";
    private static final AtomicInteger SEQUENCE = new AtomicInteger();
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");

    static DriverManagerDataSource source;
    static JdbcTemplate jdbc;
    static long originalFood;
    static Map<String, Object> originalFoodRow;
    static Map<String, Object> originalSessionRow;
    long food;

    @BeforeAll
    static void migrateExistingDatabase() {
        source = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        Flyway.configure().dataSource(source).locations("classpath:db/migration").target("30").load().migrate();
        jdbc = new JdbcTemplate(source);
        originalFood = addFood();
        jdbc.update("""
                INSERT INTO food_search_sessions
                  (id, member_id, query, normalized_query, condition_fingerprint,
                   cuisine_type_codes, category_codes, tag_codes, result_count, searched_at)
                VALUES (UNHEX(?), UNHEX(?), '라멘', '라멘', ?, 'JP', 'NOODLE', 'HOT', 1, '2026-12-13 00:00:00')
                """, SESSION_ID, SESSION_ID, HASH);
        originalFoodRow = jdbc.queryForMap("SELECT * FROM foods WHERE id=?", originalFood);
        originalSessionRow = jdbc.queryForMap("SELECT * FROM food_search_sessions WHERE id=UNHEX(?)", SESSION_ID);
        int foodCount = jdbc.queryForObject("SELECT COUNT(*) FROM foods", Integer.class);
        // V31의 비파괴 스키마 확장만 검증하며 검수본 게시 데이터는 별도 검증
        Flyway.configure().dataSource(source).locations("classpath:db/migration").target("31").load().migrate();
        new org.springframework.jdbc.datasource.init.ResourceDatabasePopulator(
                new org.springframework.core.io.ClassPathResource("db/migration/V38__add_mukbang_video_moderation.sql"))
                .execute(source);
        new org.springframework.jdbc.datasource.init.ResourceDatabasePopulator(
                new org.springframework.core.io.ClassPathResource("db/migration/V39__add_mukbang_automatic_screening.sql"))
                .execute(source);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM foods", Integer.class)).isEqualTo(foodCount);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM food_translations", Integer.class)).isZero();
    }

    @BeforeEach
    void createIndependentFood() {
        food = addFood();
    }

    @Test
    void preservesKoreanRowsAndAddsKoreanDefaultWithoutChangingFingerprint() {
        assertThat(jdbc.queryForMap("SELECT * FROM foods WHERE id=?", originalFood)).isEqualTo(originalFoodRow);
        var after = jdbc.queryForMap("SELECT * FROM food_search_sessions WHERE id=UNHEX(?)", SESSION_ID);
        assertThat(after.remove("query_locale")).isEqualTo("ko");
        // JDBC의 BINARY(16)은 byte[]이므로 값 기준으로 기존 식별자를 비교
        assertThat((byte[]) after.remove("id")).containsExactly((byte[]) originalSessionRow.get("id"));
        assertThat((byte[]) after.remove("member_id")).containsExactly((byte[]) originalSessionRow.get("member_id"));
        var expected = new java.util.HashMap<>(originalSessionRow);
        expected.remove("id");
        expected.remove("member_id");
        assertThat(after).isEqualTo(expected);
        assertThatThrownBy(() -> jdbc.update("UPDATE food_search_sessions SET query_locale='en' WHERE id=UNHEX(?)", SESSION_ID))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE food_search_sessions SET query_locale='JA' WHERE id=UNHEX(?)", SESSION_ID))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE food_search_sessions SET query_locale=NULL WHERE id=UNHEX(?)", SESSION_ID))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void enforcesTranslationIdentityAndSupportsDistinctVoicedAliasesAndSharedNames() {
        addTranslation(food);
        jdbc.update("INSERT INTO food_search_terms VALUES (?, 'ja', 'すし'), (?, 'ja', 'すじ')", food, food);
        long another = addFood();
        addTranslation(another);
        jdbc.update("INSERT INTO food_search_terms VALUES (?, 'ja', 'すし')", another);
        assertThat(jdbc.queryForList("SELECT food_id FROM food_search_terms WHERE locale='ja' AND normalized_term='すし'", Long.class))
                .containsExactlyInAnyOrder(food, another);
        assertThat(jdbc.queryForList("SELECT food_id FROM food_search_terms WHERE locale='ja' AND normalized_term='すじ'", Long.class))
                .containsExactly(food);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO food_search_terms VALUES (?, 'ja', 'すし')", food))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO food_search_terms VALUES (?, 'ja', ' ')", food))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO food_search_terms VALUES (?, 'ja', 'missing')", Long.MAX_VALUE))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> addTranslation(food)).isInstanceOf(DataAccessException.class);
        for (String invalid : new String[] {"ko", "JA", "en"}) {
            assertThatThrownBy(() -> jdbc.update("UPDATE food_translations SET locale=? WHERE food_id=?", invalid, another))
                    .isInstanceOf(DataAccessException.class);
        }
        for (String column : new String[] {"name", "short_description", "description", "sort_key"}) {
            assertThatThrownBy(() -> jdbc.update("UPDATE food_translations SET " + column + "=' ' WHERE food_id=?", another))
                    .isInstanceOf(DataAccessException.class);
        }
        for (String invalid : new String[] {"a", "A".repeat(64), "g".repeat(64)}) {
            assertThatThrownBy(() -> jdbc.update("UPDATE food_translations SET source_hash=? WHERE food_id=?", invalid, another))
                    .isInstanceOf(DataAccessException.class);
        }
        jdbc.update("DELETE FROM foods WHERE id=?", food);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM food_translations WHERE food_id=?", Integer.class, food)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM food_search_terms WHERE food_id=?", Integer.class, food)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM food_translations WHERE food_id=?", Integer.class, another)).isOne();
    }

    @Test
    void optionTranslationsKeepOriginalNamesAndFollowTheirOwnForeignKeys() {
        for (String kind : new String[] {"cuisine_type", "category", "tag"}) {
            String original = "food_" + kind + "_options";
            String translations = "food_" + kind + "_option_translations";
            jdbc.update("INSERT INTO " + original + " (option_cd, option_name) VALUES ('L10N_TEST', '기존 이름')");
            jdbc.update("INSERT INTO " + translations + " VALUES ('L10N_TEST', 'ja', '日本語', ?)", HASH);
            assertThat(jdbc.queryForObject("SELECT option_name FROM " + original + " WHERE option_cd='L10N_TEST'", String.class))
                    .isEqualTo("기존 이름");
            assertThatThrownBy(() -> jdbc.update("INSERT INTO " + translations + " VALUES ('MISSING_OPTION', 'ja', '日本語', ?)", HASH))
                    .isInstanceOf(DataAccessException.class);
            assertThatThrownBy(() -> jdbc.update("UPDATE " + translations + " SET option_name=' ' WHERE option_cd='L10N_TEST'"))
                    .isInstanceOf(DataAccessException.class);
            assertThatThrownBy(() -> jdbc.update("UPDATE " + translations + " SET locale='ko' WHERE option_cd='L10N_TEST'"))
                    .isInstanceOf(DataAccessException.class);
            assertThatThrownBy(() -> jdbc.update("UPDATE " + translations + " SET source_hash='invalid' WHERE option_cd='L10N_TEST'"))
                    .isInstanceOf(DataAccessException.class);
            jdbc.update("DELETE FROM " + original + " WHERE option_cd='L10N_TEST'");
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM " + translations + " WHERE option_cd='L10N_TEST'", Integer.class)).isZero();
        }
    }

    @Test
    void recipeTranslationSurvivesSourceRecipeIdReplacementAndCascadesWithFood() {
        addSourceRecipe(food);
        long recipeBefore = jdbc.queryForObject("SELECT id FROM food_ai_recipes WHERE food_id=?", Long.class, food);
        jdbc.update("INSERT INTO food_ai_recipe_translations(food_id, locale, summary, serving, source_hash) VALUES (?, 'ja', '概要', '2人分', ?)", food, HASH);
        long translation = jdbc.queryForObject("SELECT id FROM food_ai_recipe_translations WHERE food_id=?", Long.class, food);
        jdbc.update("INSERT INTO food_ai_recipe_translation_ingredients VALUES (?, 0, 'ご飯', '200g')", translation);
        jdbc.update("INSERT INTO food_ai_recipe_translation_steps VALUES (?, 0, '混ぜる')", translation);
        jdbc.update("DELETE FROM food_ai_recipes WHERE food_id=?", food);
        addSourceRecipe(food);
        assertThat(jdbc.queryForObject("SELECT id FROM food_ai_recipes WHERE food_id=?", Long.class, food)).isNotEqualTo(recipeBefore);
        assertThat(jdbc.queryForObject("SELECT id FROM food_ai_recipe_translations WHERE food_id=?", Long.class, food)).isEqualTo(translation);
        for (String child : new String[] {"ingredients", "steps"}) {
            String table = "food_ai_recipe_translation_" + child;
            String order = child.equals("steps") ? "step_order" : "ingredient_order";
            assertThatThrownBy(() -> jdbc.update("UPDATE " + table + " SET " + order + "=-1 WHERE translation_id=?", translation))
                    .isInstanceOf(DataAccessException.class);
        }
        assertThatThrownBy(() -> jdbc.update("UPDATE food_ai_recipe_translations SET serving=' ' WHERE id=?", translation))
                .isInstanceOf(DataAccessException.class);
        jdbc.update("DELETE FROM food_ai_recipes WHERE food_id=?", food);
        jdbc.update("DELETE FROM foods WHERE id=?", food);
        for (String table : new String[] {"food_ai_recipe_translations", "food_ai_recipe_translation_ingredients", "food_ai_recipe_translation_steps"}) {
            String key = table.equals("food_ai_recipe_translations") ? "id" : "translation_id";
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE " + key + "=?", Integer.class, translation)).isZero();
        }
    }

    @Test
    void existingCommonJpaMappingsValidateAndReadTheExpandedSchema() {
        var factory = new LocalContainerEntityManagerFactoryBean();
        factory.setDataSource(source);
        factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        factory.setPackagesToScan("com.recommendfood.common.domain");
        factory.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto", "validate",
                "hibernate.physical_naming_strategy", "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy"));
        factory.afterPropertiesSet();
        try (var entityManager = factory.getObject().createEntityManager()) {
            assertThat(entityManager.find(Food.class, originalFood).getName()).isEqualTo("기존 음식");
            var session = entityManager.find(FoodSearchSession.class, java.util.UUID.fromString("11111111-1111-1111-1111-111111111111"));
            assertThat(session.getNormalizedQuery()).isEqualTo("라멘");
            assertThat(session.getConditionFingerprint()).isEqualTo(HASH);
        } finally {
            factory.destroy();
        }
    }

    private static long addFood() {
        String slug = "localization-test-" + SEQUENCE.incrementAndGet();
        jdbc.update("""
                INSERT INTO foods (name, english_name, cuisine_type, category, short_description, description, image_url)
                VALUES ('기존 음식', ?, 'KR', 'RICE', '기존 요약', '기존 설명', '/image.png')
                """, slug);
        return jdbc.queryForObject("SELECT id FROM foods WHERE english_name=?", Long.class, slug);
    }

    private static void addTranslation(long id) {
        jdbc.update("""
                INSERT INTO food_translations(food_id, locale, name, short_description, description, sort_key, source_hash)
                VALUES (?, 'ja', '寿司', '概要', '説明', 'すし', ?)
                """, id, HASH);
    }

    private static void addSourceRecipe(long id) {
        jdbc.update("""
                INSERT INTO food_ai_recipes(food_id, summary, serving, cooking_time_minutes, difficulty, source_type)
                VALUES (?, '기존 레시피', '2인분', 10, 'EASY', 'CODEX_JSON')
                """, id);
    }
}
