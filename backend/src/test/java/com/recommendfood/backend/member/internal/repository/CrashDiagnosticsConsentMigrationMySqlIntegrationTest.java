package com.recommendfood.backend.member.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@Testcontainers(disabledWithoutDocker = true)
class CrashDiagnosticsConsentMigrationMySqlIntegrationTest {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.4")
    ).withDatabaseName("crash_consent_migration_test");

    @Test
    @DisplayName("V8은 기존 원문을 보존하고 새 오류·진단 선택 동의의 UTC 시행일과 해시를 등록한다")
    void registersNewConsentWithoutChangingExistingDocuments() {
        var dataSource = new DriverManagerDataSource(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword()
        );
        Flyway.configure().dataSource(dataSource).target("7").load().migrate();
        var jdbc = new JdbcTemplate(dataSource);
        String existingDocuments = """
                select hex(id), consent_type, document_version, title, required,
                       existing_member_confirmation_version, effective_at, content_url, content_hash
                from consent_documents
                where not (consent_type = 'CRASH_DIAGNOSTICS' and document_version = '2026-11-21')
                order by id
                """;
        var before = jdbc.queryForList(existingDocuments);

        Flyway.configure().dataSource(dataSource).target("8").load().migrate();

        assertThat(jdbc.queryForList(existingDocuments)).isEqualTo(before);
        assertThat(jdbc.queryForObject("select count(*) from consent_documents", Integer.class))
                .isEqualTo(before.size() + 1);
        var document = jdbc.queryForMap("""
                select required, existing_member_confirmation_version, content_url, content_hash,
                       date_format(effective_at, '%Y-%m-%d %H:%i:%s.%f') as utc_effective_at
                from consent_documents
                where consent_type = 'CRASH_DIAGNOSTICS' and document_version = '2026-11-21'
                """);
        assertThat(document.get("required")).isEqualTo(false);
        assertThat(document.get("existing_member_confirmation_version")).isNull();
        assertThat(document.get("utc_effective_at")).isEqualTo("2026-11-20 15:00:00.000000");
        assertThat(document.get("content_url"))
                .isEqualTo("https://meochuri.xyz/legal/consents/crash-diagnostics/2026-11-21");
        assertThat(document.get("content_hash"))
                .isEqualTo("0ed269c1d924feda100435ef9af706baf33d8a77fac7aeaf99dc51edd505b1a0");
    }
}
