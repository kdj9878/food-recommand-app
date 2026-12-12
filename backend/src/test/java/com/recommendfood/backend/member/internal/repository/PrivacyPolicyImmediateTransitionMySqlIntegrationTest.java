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
class PrivacyPolicyImmediateTransitionMySqlIntegrationTest {
    private static final String SNAPSHOT = """
            select hex(id) as id, consent_type, document_version, title, required,
                   existing_member_confirmation_version, effective_at, content_url, content_hash, created_at
            from consent_documents
            """;
    private static final String CANDIDATE = "consent_type = 'PRIVACY_PROCESSING' and document_version = '2026-12-15'";
    private static final String DECISIONS = """
            select hex(id), hex(member_id), hex(consent_document_id), decision, decided_at
            from member_consents order by id
            """;
    // 2026-12-12 08:00 UTC로 Flyway 연결의 MySQL 시각 고정
    private static final long BEFORE_TRANSITION = 1797062400L;

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.4"))
            .withDatabaseName("privacy_immediate_transition_test");

    private DriverManagerDataSource dataSource;
    private JdbcTemplate jdbc;

    @BeforeEach
    void prepareV27Database() {
        dataSource = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        var flyway = Flyway.configure().dataSource(dataSource).cleanDisabled(false).target("27").load();
        flyway.clean();
        flyway.migrate();
        jdbc = new JdbcTemplate(dataSource);
        jdbc.update("update consent_documents set created_at = '2026-12-08 12:38:00' where " + CANDIDATE);
    }

    @Test
    void transitionsUnacceptedPolicyWithoutChangingPastDecisionsOrSwitchingBack() {
        recordDecision("2026-10-27");
        var historical = jdbc.queryForList(SNAPSHOT + " where not (" + CANDIDATE + ") order by id");
        var decisions = jdbc.queryForList(DECISIONS);
        var identity = jdbc.queryForMap("select hex(id), created_at, title, required from consent_documents where " + CANDIDATE);

        migrate(BEFORE_TRANSITION);

        assertThat(jdbc.queryForList(SNAPSHOT + " where document_version <> '2026-12-12' order by id"))
                .isEqualTo(historical);
        assertThat(jdbc.queryForList(DECISIONS)).isEqualTo(decisions);
        var policy = jdbc.queryForMap("""
                select hex(id), created_at, title, required from consent_documents
                where consent_type = 'PRIVACY_PROCESSING' and document_version = '2026-12-12'
                """);
        assertThat(policy).isEqualTo(identity);
        assertThat(jdbc.queryForObject("select count(*) from consent_documents where " + CANDIDATE, Integer.class)).isZero();
        var metadata = jdbc.queryForMap("""
                select content_url, content_hash, existing_member_confirmation_version from consent_documents
                where consent_type = 'PRIVACY_PROCESSING' and document_version = '2026-12-12'
                """);
        assertThat(metadata.get("content_url")).isEqualTo("https://meochuri.xyz/legal/privacy/2026-12-12");
        assertThat(metadata.get("content_hash")).isEqualTo("068f0580103196a84589fd3317e9a6c5006388a5e91c4fff7edd9d5948cd78f9");
        assertThat(metadata.get("existing_member_confirmation_version")).isNull();
        assertThat(currentVersion("2026-12-12 08:04:59.999999")).isEqualTo("2026-10-27");
        assertThat(currentVersion("2026-12-12 08:05:00.000000")).isEqualTo("2026-12-12");
        assertThat(currentVersion("2026-12-12 08:05:00.000001")).isEqualTo("2026-12-12");
        assertThat(currentVersion("2026-12-14 15:00:00.000000")).isEqualTo("2026-12-12");
        assertThat(currentVersion("2027-01-01 00:00:00.000000")).isEqualTo("2026-12-12");
        assertThat(migrate(BEFORE_TRANSITION).migrationsExecuted).isZero();
    }

    @Test
    void refusesPolicyWithExistingDecisions() {
        recordDecision("2026-12-15");
        assertRejectedWithoutChanges(BEFORE_TRANSITION);
    }

    @Test
    void refusesUnexpectedSourceContent() {
        jdbc.update("update consent_documents set content_hash = ? where " + CANDIDATE, "a".repeat(64));
        assertRejectedWithoutChanges(BEFORE_TRANSITION);
    }

    @Test
    void refusesMissingCandidate() {
        jdbc.update("delete from consent_documents where " + CANDIDATE);
        assertRejectedWithoutChanges(BEFORE_TRANSITION);
    }

    @Test
    void refusesExistingReplacement() {
        jdbc.update("""
                insert into consent_documents
                    (id, consent_type, document_version, title, required, effective_at, content_url, content_hash, created_at)
                select unhex(repeat('ef',16)), consent_type, '2026-12-12', title, required,
                       effective_at, content_url, content_hash, created_at
                from consent_documents where
                """ + CANDIDATE);
        assertRejectedWithoutChanges(BEFORE_TRANSITION);
    }

    @Test
    void refusesAlreadyEffectiveScheduledPolicy() {
        // 2026-12-15 00:00 KST 정각에는 미래 문서 일정 변경 금지
        assertRejectedWithoutChanges(1797260400L);
    }

    @Test
    void replaysHistoricalMigrationsForFreshDatabaseAfterOriginalEffectiveDate() {
        // 미래의 신규 DB에서 V23·V28을 연속 적용하는 설치 경로
        jdbc.update("update consent_documents set created_at = '2026-12-15 00:00:00' where " + CANDIDATE);
        migrate(1797292800L);
        assertThat(currentVersion("2026-12-15 00:00:00")).isEqualTo("2026-12-12");
        assertThat(jdbc.queryForObject("select count(*) from consent_documents where " + CANDIDATE, Integer.class)).isZero();
    }

    private void assertRejectedWithoutChanges(long epochSeconds) {
        var documents = jdbc.queryForList(SNAPSHOT + " order by id");
        var decisions = jdbc.queryForList(DECISIONS);
        assertThatThrownBy(() -> migrate(epochSeconds)).hasStackTraceContaining("chk_privacy_schedule_guard");
        assertThat(jdbc.queryForList(SNAPSHOT + " order by id")).isEqualTo(documents);
        assertThat(jdbc.queryForList(DECISIONS)).isEqualTo(decisions);
    }

    private org.flywaydb.core.api.output.MigrateResult migrate(long epochSeconds) {
        return Flyway.configure().dataSource(dataSource).initSql("SET timestamp = " + epochSeconds)
                .target("28").load().migrate();
    }

    private String currentVersion(String asOf) {
        return jdbc.queryForObject("""
                select document_version from consent_documents
                where consent_type = 'PRIVACY_PROCESSING' and effective_at <= ?
                order by effective_at desc, created_at desc, id desc limit 1
                """, String.class, asOf);
    }

    private void recordDecision(String version) {
        jdbc.update("""
                insert into member_profiles (id, created_at, status, updated_at)
                values (unhex(repeat('ab',16)), '2026-12-01 00:00:00', 'ACTIVE', '2026-12-01 00:00:00')
                """);
        jdbc.update("""
                insert into member_consents (id, member_id, consent_document_id, decision, decided_at)
                select unhex(repeat('cd',16)), unhex(repeat('ab',16)), id, 'AGREED', '2026-12-01 00:00:00'
                from consent_documents where consent_type = 'PRIVACY_PROCESSING' and document_version = ?
                """, version);
    }
}
