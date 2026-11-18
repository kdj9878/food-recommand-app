package com.recommendfood.backend.food.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DataAccessException;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class FoodTagGroupMigrationMySqlIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");

    @Test
    void backfillsExistingTagsPreservesNamesAndLinksAndChecksFutureGroups() throws Exception {
        var source = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        var jdbc = new JdbcTemplate(source);
        jdbc.execute("create table food_tag_options (option_cd varchar(20) primary key, option_name varchar(20) not null)");
        jdbc.execute("create table food_tags (food_id bigint not null, tag varchar(20) not null)");
        var groups = Map.of(
                "PORK", "INGREDIENT", "LIGHT", "MEAL_CHARACTERISTICS", "STEAMED", "COOKING_METHOD",
                "SPICY", "FLAVOR", "SOFT", "TEXTURE_TEMPERATURE", "RICE", "FOOD_FORM",
                "SAUCE", "SAUCE", "HOME_MEAL", "DINING_CONTEXT", "UNLISTED", "OTHER");
        for (var code : groups.keySet()) {
            jdbc.update("insert into food_tag_options values (?, ?)", code, "기존 " + code);
        }
        jdbc.update("insert into food_tags values (101, 'PORK')");
        var before = jdbc.queryForList("select option_cd, option_name from food_tag_options order by option_cd");

        try (var connection = source.getConnection()) {
            ScriptUtils.executeSqlScript(connection,
                    new org.springframework.core.io.support.EncodedResource(
                            new ClassPathResource("db/migration/V13__add_food_tag_group.sql"), StandardCharsets.UTF_8));
        }

        assertThat(jdbc.queryForList("select option_cd, option_name from food_tag_options order by option_cd"))
                .isEqualTo(before);
        assertThat(jdbc.queryForObject("select tag from food_tags where food_id=101", String.class)).isEqualTo("PORK");
        for (var entry : groups.entrySet()) {
            assertThat(jdbc.queryForObject("select group_code from food_tag_options where option_cd=?",
                    String.class, entry.getKey())).isEqualTo(entry.getValue());
        }
        jdbc.update("insert into food_tag_options (option_cd, option_name) values ('FUTURE', '새 태그')");
        assertThat(jdbc.queryForObject("select group_code from food_tag_options where option_cd='FUTURE'", String.class))
                .isEqualTo("OTHER");
        jdbc.update("update food_tag_options set group_code='DINING_CONTEXT' where option_cd='PORK'");
        assertThat(jdbc.queryForObject("select group_code from food_tag_options where option_cd='PORK'", String.class))
                .isEqualTo("DINING_CONTEXT");
        assertThatThrownBy(() -> jdbc.update("update food_tag_options set group_code='UNKNOWN' where option_cd='PORK'"))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("chk_food_tag_group");
        assertThatThrownBy(() -> jdbc.update("update food_tag_options set group_code='ingredient' where option_cd='PORK'"))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("chk_food_tag_group");
        assertThatThrownBy(() -> jdbc.update("update food_tag_options set group_code=null where option_cd='PORK'"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
