package com.recommendfood.backend.updates.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.ZoneOffset;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class Release103UpdateHistoryMigrationMySqlIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("release_update_test")
            .withUrlParam("connectionTimeZone", "UTC")
            .withUrlParam("forceConnectionTimeZoneToSession", "true");

    @Test
    void registersReleaseWithoutChangingHistoryAndPublishesAtSpecifiedInstant() {
        var dataSource = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        Flyway.configure().dataSource(dataSource).target("16").load().migrate();
        var jdbc = new JdbcTemplate(dataSource);
        jdbc.update("""
                insert into service_updates (title, app_version, published_at)
                values ('기존 서버 내역', null, '2026-11-23 00:00:00.000000')
                """);
        jdbc.update("""
                insert into service_update_changes
                select id, 0, 'SERVER', '기존 안내' from service_updates where title = '기존 서버 내역'
                """);
        var existing = jdbc.queryForList("select * from service_updates order by id");
        var existingChanges = jdbc.queryForList("select * from service_update_changes order by update_id, change_order");
        var flyway = Flyway.configure().dataSource(dataSource).target("17").load();

        assertThat(flyway.migrate().migrationsExecuted).isEqualTo(1);

        assertThat(jdbc.queryForList("""
                select * from service_updates where app_version is null or app_version <> '1.0.3' order by id
                """))
                .isEqualTo(existing);
        assertThat(jdbc.queryForList("""
                select c.* from service_update_changes c join service_updates u on u.id = c.update_id
                where u.app_version is null or u.app_version <> '1.0.3' order by c.update_id, c.change_order
                """)).isEqualTo(existingChanges);
        assertThat(jdbc.queryForObject("select title from service_updates where app_version = '1.0.3'", String.class))
                .contains("빌드 14");
        var changes = jdbc.queryForList("""
                select c.change_order, c.category, c.description from service_update_changes c
                join service_updates u on u.id = c.update_id where u.app_version = '1.0.3'
                order by c.change_order
                """);
        assertThat(changes).hasSize(7);
        assertThat(changes).extracting(row -> ((Number) row.get("change_order")).intValue())
                .containsExactly(0, 1, 2, 3, 4, 5, 6);
        assertThat(changes).extracting(row -> row.get("category"))
                .containsExactly("APP", "APP", "APP", "APP", "APP", "SERVER", "FOOD");
        assertThat(changes).allSatisfy(row -> assertThat((String) row.get("description")).isNotBlank());
        var publishedAt = Instant.parse("2026-11-24T15:00:00Z");
        assertThat(publishedCount(jdbc, publishedAt.minusNanos(1000))).isZero();
        assertThat(publishedCount(jdbc, publishedAt)).isEqualTo(1);
        assertThat(jdbc.queryForList("""
                select app_version from service_updates order by published_at desc, id desc
                """, String.class)).containsExactly("1.0.3", null, "1.0.2", "1.0.1", "1.0.0");

        var allUpdates = jdbc.queryForList("select * from service_updates order by id");
        var allChanges = jdbc.queryForList("select * from service_update_changes order by update_id, change_order");
        assertThat(flyway.migrate().migrationsExecuted).isZero();
        assertThat(jdbc.queryForList("select * from service_updates order by id")).isEqualTo(allUpdates);
        assertThat(jdbc.queryForList("select * from service_update_changes order by update_id, change_order"))
                .isEqualTo(allChanges);
    }

    private int publishedCount(JdbcTemplate jdbc, Instant now) {
        return jdbc.queryForObject("""
                select count(*) from service_updates where app_version = '1.0.3' and published_at <= ?
                """, Integer.class, now.atOffset(ZoneOffset.UTC));
    }
}
