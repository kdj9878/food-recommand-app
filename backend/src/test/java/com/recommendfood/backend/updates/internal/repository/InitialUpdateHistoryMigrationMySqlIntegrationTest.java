package com.recommendfood.backend.updates.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class InitialUpdateHistoryMigrationMySqlIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("update_history_test");

    private DriverManagerDataSource dataSource;
    private JdbcTemplate jdbc;

    @BeforeEach
    void prepareV10() {
        dataSource = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        var flyway = Flyway.configure().dataSource(dataSource).cleanDisabled(false).target("10").load();
        flyway.clean();
        flyway.migrate();
        jdbc = new JdbcTemplate(dataSource);
    }

    @Test
    void registersVersionHistoryWithOrderedDetailsAndPreservesExistingRecords() {
        jdbc.update("""
                insert into service_updates (id, title, app_version, published_at)
                values (100, '기존 서비스 내역', null, '2026-11-10 00:00:00.000000')
                """);
        jdbc.update("insert into service_update_changes values (100, 0, 'FOOD', '기존 음식 안내')");
        var existing = snapshot();

        migrate();

        assertThat(jdbc.queryForList("""
                select app_version from service_updates where app_version is not null
                order by published_at desc, id desc
                """, String.class)).containsExactly("1.0.2", "1.0.1", "1.0.0");
        assertThat(snapshot()).isEqualTo(existing);
        assertThat(jdbc.queryForObject("""
                select count(*) from service_updates where app_version is not null
                and published_at = '2026-11-11 15:00:00.000000'
                """, Integer.class)).isEqualTo(3);

        for (var version : List.of("1.0.0", "1.0.1", "1.0.2")) {
            var changes = jdbc.queryForList("""
                    select c.change_order, c.category, c.description from service_update_changes c
                    join service_updates u on u.id = c.update_id where u.app_version = ?
                    order by c.change_order
                    """, version);
            assertThat(changes).hasSize(switch (version) {
                case "1.0.0" -> 5;
                case "1.0.1" -> 2;
                default -> 3;
            });
            for (int i = 0; i < changes.size(); i++) {
                assertThat(((Number) changes.get(i).get("change_order")).intValue()).isEqualTo(i);
                assertThat(changes.get(i).get("category")).isIn("APP", "SERVER", "FOOD");
                assertThat((String) changes.get(i).get("description")).isNotBlank();
            }
        }
        assertThat(jdbc.queryForObject("""
                select c.description from service_update_changes c join service_updates u on u.id = c.update_id
                where u.app_version = '1.0.1' and c.category = 'SERVER'
                """, String.class)).contains("반복을 줄여");
        assertThat(jdbc.queryForObject("""
                select c.description from service_update_changes c join service_updates u on u.id = c.update_id
                where u.app_version = '1.0.2' and c.change_order = 0
                """, String.class)).contains("좌우로");

        var allRows = jdbc.queryForList("select * from service_updates order by id");
        var allChanges = jdbc.queryForList("select * from service_update_changes order by update_id, change_order");
        migrate();
        assertThat(jdbc.queryForList("select * from service_updates order by id")).isEqualTo(allRows);
        assertThat(jdbc.queryForList("select * from service_update_changes order by update_id, change_order"))
                .isEqualTo(allChanges);
    }

    private List<Map<String, Object>> snapshot() {
        return jdbc.queryForList("""
                select u.*, c.change_order, c.category, c.description
                from service_updates u join service_update_changes c on c.update_id = u.id where u.id = 100
                """);
    }

    private void migrate() {
        Flyway.configure().dataSource(dataSource).target("11").load().migrate();
    }
}
