package com.recommendfood.backend.member.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class JapaneseLaunchMigrationMySqlIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");

    @TempDir
    Path migrations;

    @Test
    void upgradesV40WithoutOutOfOrderAndPreservesExistingPolicyConsentAndUpdates() throws Exception {
        var source = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        Flyway.configure().dataSource(source).target("31").load().migrate();
        // 카탈로그 데이터 전제와 분리해 V40 이후의 실제 Flyway 버전 순서 검증
        for (var file : new String[] {"V40__register_2026_12_21_privacy_policy.sql",
                "V41__add_japanese_update_translations.sql", "V42__add_consent_document_presentations.sql"}) {
            try (var input = new ClassPathResource("db/migration/" + file).getInputStream()) {
                Files.copy(input, migrations.resolve(file));
            }
        }
        var configuration = Flyway.configure().dataSource(source)
                .locations("filesystem:" + migrations.toAbsolutePath()).ignoreMigrationPatterns("*:missing");
        configuration.target("40").load().migrate();
        var jdbc = new JdbcTemplate(source);
        jdbc.update("""
                insert into member_profiles (id, created_at, status, updated_at)
                values (unhex(repeat('ab',16)), '2026-12-01 00:00:00', 'ACTIVE', '2026-12-01 00:00:00')
                """);
        jdbc.update("""
                insert into member_consents (id, member_id, consent_document_id, decision, decided_at)
                select unhex(repeat('cd',16)), unhex(repeat('ab',16)), id, 'AGREED', '2026-12-01 00:00:00'
                from consent_documents where consent_type='PRIVACY_PROCESSING' and document_version='2026-12-12'
                """);
        // BINARY UUID의 참조 동일성이 아닌 실제 정책 값 비교
        String documentQuery = """
                select hex(id), consent_type, document_version, title, required,
                       existing_member_confirmation_version, effective_at, content_url, content_hash, created_at
                from consent_documents order by id
                """;
        var documents = jdbc.queryForList(documentQuery);
        var updates = jdbc.queryForList("select * from service_updates order by id");
        String consentQuery = "select hex(id), hex(member_id), hex(consent_document_id), decision, decided_at from member_consents";
        var consents = jdbc.queryForList(consentQuery);
        assertThat(consents).hasSize(1);
        assertThat(updates).isNotEmpty();

        var flyway = configuration.target("42").load();
        assertThat(flyway.getConfiguration().isOutOfOrder()).isFalse();
        assertThat(flyway.migrate().migrationsExecuted).isEqualTo(2);
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("42");
        assertThat(jdbc.queryForList(documentQuery)).isEqualTo(documents);
        assertThat(jdbc.queryForList("select * from service_updates order by id")).isEqualTo(updates);
        assertThat(jdbc.queryForList(consentQuery)).isEqualTo(consents);
        assertThat(jdbc.queryForObject("select presentation_locale from member_consents", String.class)).isEqualTo("ko");
        assertThat(jdbc.queryForObject("select count(*) from member_consents where document_translation_id is not null", Integer.class)).isZero();
        for (var table : new String[] {"service_update_translations", "service_update_translation_changes", "consent_document_translations"}) {
            assertThat(jdbc.queryForObject("select count(*) from " + table, Integer.class)).isZero();
        }
        assertThat(flyway.migrate().migrationsExecuted).isZero();
    }
}
