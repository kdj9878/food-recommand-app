package com.recommendfood.backend.member.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@Testcontainers(disabledWithoutDocker = true)
class LegalDocumentRescheduleMigrationMySqlIntegrationTest {
    private static final String DOCUMENT_SNAPSHOT = """
            select hex(id) as id, consent_type, document_version, title, required,
                   existing_member_confirmation_version, effective_at, content_url, content_hash, created_at
            from consent_documents
            """;
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.4"))
            .withDatabaseName("legal_reschedule_test");

    private DriverManagerDataSource dataSource;
    private JdbcTemplate jdbc;

    @BeforeEach
    void prepareIsolatedV8Database() {
        dataSource = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        var flyway = Flyway.configure().dataSource(dataSource).cleanDisabled(false).target("8").load();
        flyway.clean();
        flyway.migrate();
        jdbc = new JdbcTemplate(dataSource);
    }

    @Test
    void reschedulesOnlyUnacceptedFutureDocumentsAndPreservesIdsAndPastDecisions() {
        recordDecision("2026-09-01");
        var old = jdbc.queryForList(DOCUMENT_SNAPSHOT + " where document_version = '2026-09-01' order by id");
        var identities = jdbc.queryForList("select hex(id), created_at, title, required from consent_documents order by id");
        String decisionSnapshot = "select hex(id), hex(member_id), hex(consent_document_id), decision, decided_at from member_consents";
        var decisions = jdbc.queryForList(decisionSnapshot);
        migrate();
        assertThat(jdbc.queryForList(DOCUMENT_SNAPSHOT + " where document_version = '2026-09-01' order by id"))
                .isEqualTo(old);
        assertThat(jdbc.queryForList("select hex(id), created_at, title, required from consent_documents order by id"))
                .isEqualTo(identities);
        assertThat(jdbc.queryForList(decisionSnapshot)).isEqualTo(decisions);
        assertThat(jdbc.queryForObject("select count(*) from consent_documents", Integer.class)).isEqualTo(9);
        assertThat(jdbc.queryForObject("select count(*) from consent_documents where document_version = '2026-11-21'",
                Integer.class)).isZero();
        assertThat(jdbc.queryForObject("""
                select count(*) from consent_documents where document_version = '2026-10-27'
                  and effective_at = '2026-10-26 15:00:00.000000'
                  and content_url like '%/2026-10-27'
                """, Integer.class)).isEqualTo(3);
        assertThat(jdbc.queryForObject("""
                select existing_member_confirmation_version from consent_documents
                where consent_type = 'SERVICE_TERMS' and document_version = '2026-10-27'
                """, String.class)).isEqualTo("2026-10-27");
        assertThat(jdbc.queryForObject("""
                select count(*) from consent_documents where document_version = '2026-10-27'
                  and consent_type <> 'SERVICE_TERMS' and existing_member_confirmation_version is null
                """, Integer.class)).isEqualTo(2);
        for (String asOf : new String[]{"2026-10-26 15:00:00", "2026-11-21 15:00:00"}) {
            assertThat(jdbc.queryForObject("""
                    select document_version from consent_documents where consent_type = 'CRASH_DIAGNOSTICS'
                    and effective_at <= ? order by effective_at desc limit 1
                    """, String.class, asOf)).isEqualTo("2026-10-27");
        }
    }

    @Test
    void refusesToRewriteDocumentsWithExistingDecisions() {
        recordDecision("2026-11-21");
        assertRejectedWithoutDocumentChanges();
    }

    @Test
    void refusesUnexpectedSourceContent() {
        jdbc.update("update consent_documents set content_hash = ? where document_version = '2026-11-21' and consent_type = 'SERVICE_TERMS'",
                "a".repeat(64));
        assertRejectedWithoutDocumentChanges();
    }

    @Test
    void refusesMissingCandidates() {
        jdbc.update("delete from consent_documents where document_version = '2026-11-21' and consent_type = 'SERVICE_TERMS'");
        assertRejectedWithoutDocumentChanges();
    }

    @Test
    void refusesExistingReplacementVersion() {
        jdbc.update("update consent_documents set document_version = '2026-10-27' where document_version = '2026-11-21' and consent_type = 'SERVICE_TERMS'");
        assertRejectedWithoutDocumentChanges();
    }

    private void assertRejectedWithoutDocumentChanges() {
        var before = jdbc.queryForList(DOCUMENT_SNAPSHOT + " order by id");
        assertThatThrownBy(this::migrate).hasStackTraceContaining("chk_legal_revision_guard");
        assertThat(jdbc.queryForList(DOCUMENT_SNAPSHOT + " order by id")).isEqualTo(before);
    }

    private void migrate() {
        Flyway.configure().dataSource(dataSource).target("9").load().migrate();
    }

    private void recordDecision(String version) {
        jdbc.update("""
                insert into member_profiles (id, created_at, status, updated_at)
                values (unhex(repeat('ab',16)), '2026-10-26 15:00:00', 'ACTIVE', '2026-10-26 15:00:00')
                """);
        jdbc.update("""
                insert into member_consents (id, member_id, consent_document_id, decision, decided_at)
                select unhex(repeat('cd',16)), unhex(repeat('ab',16)), id, 'AGREED', '2026-10-26 15:00:00'
                from consent_documents where document_version = ? and consent_type = 'SERVICE_TERMS'
                """, version);
    }
}
