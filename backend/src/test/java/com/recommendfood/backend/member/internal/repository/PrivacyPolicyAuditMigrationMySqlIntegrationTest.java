package com.recommendfood.backend.member.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@Testcontainers(disabledWithoutDocker = true)
class PrivacyPolicyAuditMigrationMySqlIntegrationTest {

    private static final String SNAPSHOT = """
            select hex(id) as id, consent_type, document_version, title, required,
                   existing_member_confirmation_version, effective_at, content_url, content_hash, created_at
            from consent_documents
            """;

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.4"))
            .withDatabaseName("privacy_policy_audit_test");

    private DriverManagerDataSource dataSource;
    private JdbcTemplate jdbc;

    @BeforeEach
    void prepareV22Database() {
        dataSource = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        var flyway = Flyway.configure().dataSource(dataSource).cleanDisabled(false).target("22").load();
        flyway.clean();
        flyway.migrate();
        jdbc = new JdbcTemplate(dataSource);
    }

    @Test
    @DisplayName("V23은 기존 원문과 결정을 보존하고 시행 경계에서 확인 전용 처리방침을 선택한다")
    void registersNoticeOnlyPolicyAtKoreanEffectiveBoundary() {
        jdbc.update("""
                insert into member_profiles (id, created_at, status, updated_at)
                values (unhex(repeat('ab',16)), '2026-12-01 00:00:00', 'ACTIVE', '2026-12-01 00:00:00')
                """);
        jdbc.update("""
                insert into member_consents (id, member_id, consent_document_id, decision, decided_at)
                select unhex(repeat('cd',16)), unhex(repeat('ab',16)), id, 'AGREED', '2026-12-01 00:00:00'
                from consent_documents
                where consent_type = 'PRIVACY_PROCESSING' and document_version = '2026-10-27'
                """);
        var existing = jdbc.queryForList(SNAPSHOT + " order by id");
        String decisions = "select hex(id), hex(member_id), hex(consent_document_id), decision, decided_at from member_consents";
        var previousDecisions = jdbc.queryForList(decisions);

        migrate();

        assertThat(jdbc.queryForList(SNAPSHOT + " where document_version <> '2026-12-15' order by id"))
                .isEqualTo(existing);
        assertThat(jdbc.queryForList(decisions)).isEqualTo(previousDecisions);
        var policy = jdbc.queryForMap("""
                select required, existing_member_confirmation_version, content_url, content_hash,
                       date_format(effective_at, '%Y-%m-%d %H:%i:%s.%f') as effective_at_utc
                from consent_documents
                where consent_type = 'PRIVACY_PROCESSING' and document_version = '2026-12-15'
                """);
        assertThat(policy.get("required")).isEqualTo(true);
        assertThat(policy.get("existing_member_confirmation_version")).isNull();
        assertThat(policy.get("content_url")).isEqualTo("https://meochuri.xyz/legal/privacy/2026-12-15");
        assertThat(policy.get("content_hash"))
                .isEqualTo("b1e0ed4661ebd2c54bc15b06592e91c4b04025792e2529a3fc537738fdbe4f67");
        assertThat(policy.get("effective_at_utc")).isEqualTo("2026-12-14 15:00:00.000000");
        assertThat(currentVersion("2026-12-14 14:59:59.999999")).isEqualTo("2026-10-27");
        assertThat(currentVersion("2026-12-14 15:00:00.000000")).isEqualTo("2026-12-15");
        assertThat(currentVersion("2026-12-15 15:00:00.000000")).isEqualTo("2026-12-15");
        assertThat(jdbc.queryForObject("select count(*) from consent_documents", Integer.class))
                .isEqualTo(existing.size() + 1);
        assertThat(migrate().migrationsExecuted).isZero();
    }

    @Test
    @DisplayName("같은 처리방침 버전이 미리 있으면 기존 행을 덮어쓰지 않고 등록을 거부한다")
    void refusesUnexpectedExistingRevision() {
        jdbc.update("""
                insert into consent_documents
                    (id, consent_type, document_version, title, required, existing_member_confirmation_version,
                     effective_at, content_url, content_hash, created_at)
                select unhex(repeat('ef',16)), consent_type, '2026-12-15', title, required, null,
                       effective_at, content_url, content_hash, created_at
                from consent_documents
                where consent_type = 'PRIVACY_PROCESSING' and document_version = '2026-10-27'
                """);
        var before = jdbc.queryForList(SNAPSHOT + " order by id");

        assertThatThrownBy(this::migrate).hasStackTraceContaining("uk_consent_document_type_version");
        assertThat(jdbc.queryForList(SNAPSHOT + " order by id")).isEqualTo(before);
    }

    private String currentVersion(String asOf) {
        return jdbc.queryForObject("""
                select document_version from consent_documents
                where consent_type = 'PRIVACY_PROCESSING' and effective_at <= ?
                order by effective_at desc, created_at desc, id desc limit 1
                """, String.class, asOf);
    }

    private org.flywaydb.core.api.output.MigrateResult migrate() {
        return Flyway.configure().dataSource(dataSource).target("23").load().migrate();
    }
}
