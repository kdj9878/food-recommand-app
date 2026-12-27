package com.recommendfood.backend.updates.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class BilingualUpdateHistoryMigrationMySqlIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withUrlParam("connectionTimeZone", "UTC")
            .withUrlParam("forceConnectionTimeZoneToSession", "true");

    @TempDir
    Path migrations;

    @Test
    void preservesHistoryAndPublishesCompleteBilingualReleasesOnce() throws Exception {
        var source = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        // 음식 카탈로그 데이터 전제와 분리해 실제 업데이트 스키마와 등록 SQL 검증
        for (var name : List.of("V10__create_service_updates.sql", "V11__register_initial_update_history.sql",
                "V17__register_1_0_3_update_history.sql", "V41__add_japanese_update_translations.sql",
                "V44__register_bilingual_update_history.sql")) {
            try (var input = new ClassPathResource("db/migration/" + name).getInputStream()) {
                Files.copy(input, migrations.resolve(name));
            }
        }
        var configuration = Flyway.configure().dataSource(source).locations("filesystem:" + migrations);
        configuration.target("41").load().migrate();
        var jdbc = new JdbcTemplate(source);
        var existing = jdbc.queryForList("select * from service_updates order by id");
        var existingChanges = jdbc.queryForList("select * from service_update_changes order by update_id, change_order");
        var flyway = configuration.target("44").load();

        assertThat(flyway.migrate().migrationsExecuted).isEqualTo(1);
        assertThat(jdbc.queryForList("select * from service_updates where app_version <= '1.0.3' order by id"))
                .isEqualTo(existing);
        assertThat(jdbc.queryForList("""
                select c.* from service_update_changes c join service_updates u on u.id = c.update_id
                where u.app_version <= '1.0.3' order by c.update_id, c.change_order
                """)).isEqualTo(existingChanges);
        var repository = new JapaneseUpdateRepository(new NamedParameterJdbcTemplate(jdbc));
        var publishedAt = Instant.parse("2026-12-26T15:00:00Z");
        assertThat(repository.findPublished(publishedAt.minusNanos(1000), null, 0, 20))
                .extracting(JapaneseUpdateRepository.EntryText::appVersion)
                .containsExactly("1.0.3", "1.0.2", "1.0.1", "1.0.0");
        var entries = repository.findPublished(publishedAt, null, 0, 20);
        assertThat(entries).extracting(JapaneseUpdateRepository.EntryText::appVersion)
                .containsExactly("1.0.8", "1.0.7", "1.0.6", "1.0.5", "1.0.4", "1.0.3", "1.0.2", "1.0.1", "1.0.0");
        for (var entry : entries) {
            assertThat(entry.title()).isNotBlank();
            var korean = jdbc.queryForList("""
                    select change_order, category, description from service_update_changes
                    where update_id = ? order by change_order
                    """, entry.id());
            assertThat(entry.changes()).hasSameSizeAs(korean);
            for (int i = 0; i < korean.size(); i++) {
                assertThat(((Number) korean.get(i).get("change_order")).intValue()).isEqualTo(i);
                assertThat(entry.changes().get(i).category()).isEqualTo(korean.get(i).get("category"));
                assertThat(entry.changes().get(i).description()).isNotBlank()
                        .isNotEqualTo(korean.get(i).get("description"));
            }
        }
        assertThat(entries).extracting(entry -> entry.changes().size()).containsExactly(3, 1, 1, 1, 2, 7, 3, 2, 5);
        assertThat(jdbc.queryForObject("""
                select count(*) from service_updates where app_version >= '1.0.4' and published_at <= ?
                """, Integer.class, publishedAt.minusNanos(1000).atOffset(ZoneOffset.UTC))).isZero();
        var first = repository.findPublished(publishedAt, null, 0, 2);
        var last = first.getLast();
        assertThat(repository.findPublished(publishedAt, last.publishedAt(), last.id(), 20))
                .containsExactlyElementsOf(entries.subList(2, entries.size()));
        assertThat(flyway.migrate().migrationsExecuted).isZero();
        assertThat(repository.findPublished(publishedAt, null, 0, 20)).isEqualTo(entries);
        assertThat(jdbc.queryForObject("select count(*) from service_updates", Integer.class)).isEqualTo(9);
    }
}
