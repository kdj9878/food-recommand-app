package com.recommendfood.backend.food.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.jdbc.datasource.init.ScriptStatementFailedException;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class FoodCategoryCorrectionMigrationMySqlIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");

    private DriverManagerDataSource source;
    private JdbcTemplate jdbc;

    private static final Map<String, String> EXPECTED = Map.of(
            "mala-xiangguo", "STIR_FRY", "pad-thai", "NOODLES", "banh-mi", "BREAD",
            "hamburger", "BREAD", "nachos", "SNACK", "vietnamese-spring-rolls", "SSAM",
            "jeyuk-bokkeum", "STIR_FRY", "fajita", "TORTILLA");

    @BeforeEach
    void prepareV15() {
        source = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        var flyway = Flyway.configure().dataSource(source).cleanDisabled(false).target("15").load();
        flyway.clean();
        flyway.migrate();
        jdbc = new JdbcTemplate(source);
        for (var entry : Map.ofEntries(
                Map.entry("mala-xiangguo", "SOUP"), Map.entry("pad-thai", "SOUP"), Map.entry("banh-mi", "NOODLES"),
                Map.entry("hamburger", "MEAT"), Map.entry("nachos", "MEAT"), Map.entry("vietnamese-spring-rolls", "SALAD"),
                Map.entry("jeyuk-bokkeum", "MEAT"), Map.entry("fajita", "MEAT"),
                Map.entry("green-curry", "SOUP"), Map.entry("red-curry", "SOUP"),
                Map.entry("hot-pot", "SOUP"), Map.entry("taco", "MEAT")).entrySet()) {
            jdbc.update("""
                    insert into foods (english_name, name, category, cuisine_type, description, short_description, image_url)
                    values (?, ?, ?, 'TEST', '기존 설명', '기존 요약', '/original.png')
                    """, entry.getKey(), entry.getKey(), entry.getValue());
        }
        jdbc.update("insert into food_tags (food_id, tag) select id, 'CUSTOM' from foods where english_name='banh-mi'");
        jdbc.update("""
                insert into liked_foods (created_at, food_id, member_id)
                select '2026-11-25 00:00:00', id, unhex(repeat('01', 16)) from foods where english_name='banh-mi'
                """);
    }

    @Test
    void correctsCategoriesAndPreservesFoodIdentityAndLinkedData() {
        var foods = jdbc.queryForList("select id, english_name, name, cuisine_type, description, short_description, image_url from foods order by id");
        var tags = jdbc.queryForList("select * from food_tags order by food_id, tag");
        var likes = jdbc.queryForList("select id, created_at, food_id, hex(member_id) from liked_foods order by id");
        var recipes = jdbc.queryForList("select * from food_ai_recipes order by id");
        var unchanged = jdbc.queryForList("select id, category from foods where english_name not in ('mala-xiangguo', 'pad-thai', 'banh-mi', 'hamburger', 'nachos', 'vietnamese-spring-rolls', 'jeyuk-bokkeum', 'fajita') order by id");

        migrate();

        EXPECTED.forEach((key, category) -> assertThat(jdbc.queryForObject(
                "select category from foods where english_name=?", String.class, key)).isEqualTo(category));
        assertThat(jdbc.queryForObject("select option_name from food_category_options where option_cd='BREAD'", String.class))
                .isEqualTo("샌드위치·빵");
        assertThat(jdbc.queryForObject("select option_name from food_category_options where option_cd='TORTILLA'", String.class))
                .isEqualTo("토르티야 요리");
        assertThat(jdbc.queryForList("select id, english_name, name, cuisine_type, description, short_description, image_url from foods order by id")).isEqualTo(foods);
        assertThat(jdbc.queryForList("select * from food_tags order by food_id, tag")).isEqualTo(tags);
        assertThat(jdbc.queryForList("select id, created_at, food_id, hex(member_id) from liked_foods order by id")).isEqualTo(likes);
        assertThat(jdbc.queryForList("select * from food_ai_recipes order by id")).isEqualTo(recipes);
        assertThat(jdbc.queryForList("select id, category from foods where english_name not in ('mala-xiangguo', 'pad-thai', 'banh-mi', 'hamburger', 'nachos', 'vietnamese-spring-rolls', 'jeyuk-bokkeum', 'fajita') order by id")).isEqualTo(unchanged);
        assertThat(jdbc.queryForList("select english_name from foods where category='SOUP'", String.class))
                .doesNotContain("mala-xiangguo", "pad-thai").contains("green-curry", "red-curry", "hot-pot");
    }

    @Test
    void skipsMissingFoodsWithoutCreatingThem() {
        jdbc.update("delete from foods where english_name='pad-thai'");
        var count = jdbc.queryForObject("select count(*) from foods", Integer.class);
        migrate();
        assertThat(jdbc.queryForObject("select count(*) from foods", Integer.class)).isEqualTo(count);
        assertThat(jdbc.queryForObject("select category from foods where english_name='banh-mi'", String.class)).isEqualTo("BREAD");
    }

    @ParameterizedTest
    @ValueSource(strings = {"banh-mi", "jeyuk-bokkeum", "fajita"})
    void rejectsUnexpectedSourceCategoryBeforeMutation(String foodKey) {
        jdbc.update("update foods set category='RICE' where english_name=?", foodKey);
        assertRejectedWithoutChanges();
    }

    @Test
    void rejectsMissingV15OptionBeforeMutation() {
        jdbc.update("delete from food_category_options where option_cd='SSAM'");
        assertRejectedWithoutChanges();
    }

    @ParameterizedTest
    @ValueSource(strings = {"BREAD", "TORTILLA"})
    void rejectsExistingNewOptionWithoutOverwritingIt(String code) {
        jdbc.update("insert into food_category_options values (?, '기존 분류')", code);
        assertRejectedWithoutChanges();
    }

    private void assertRejectedWithoutChanges() {
        var foods = jdbc.queryForList("select id, category from foods order by id");
        var options = jdbc.queryForList("select * from food_category_options order by option_cd");
        assertThatThrownBy(this::migrate).isInstanceOf(ScriptStatementFailedException.class);
        assertThat(jdbc.queryForList("select id, category from foods order by id")).isEqualTo(foods);
        assertThat(jdbc.queryForList("select * from food_category_options order by option_cd")).isEqualTo(options);
    }

    @Test
    void alignsSearchOptionsAndPreservesExistingLabelsAndTags() {
        jdbc.update("insert into food_tag_options (option_cd, option_name) values ('EGG', '계란')");
        jdbc.update("insert into food_tags (food_id, tag) select id, 'CURRY' from foods where english_name='green-curry'");
        Flyway.configure().dataSource(source).target("29").load().migrate();

        assertThat(jdbc.queryForObject("select category from foods where english_name='taco'", String.class))
                .isEqualTo("TORTILLA");
        assertThat(jdbc.queryForObject("select option_name from food_tag_options where option_cd='EGG'", String.class))
                .isEqualTo("계란");
        assertThat(jdbc.queryForObject("select group_code from food_tag_options where option_cd='CHEWY'", String.class))
                .isEqualTo("TEXTURE_TEMPERATURE");
        assertThat(jdbc.queryForList("""
                select tag from food_tags join foods on foods.id=food_id
                where english_name in ('green-curry','banh-mi','oyakodon')
                """, String.class)).containsOnlyOnce("CURRY", "CUSTOM", "EGG", "CHICKEN");
    }

    private void migrate() {
        try (var connection = source.getConnection()) {
            connection.setAutoCommit(false);
            try {
                ScriptUtils.executeSqlScript(connection, new EncodedResource(new ClassPathResource(
                        "db/migration/V16__correct_food_categories.sql"), StandardCharsets.UTF_8));
            } catch (RuntimeException exception) {
                connection.rollback();
                throw exception;
            }
        } catch (java.sql.SQLException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
