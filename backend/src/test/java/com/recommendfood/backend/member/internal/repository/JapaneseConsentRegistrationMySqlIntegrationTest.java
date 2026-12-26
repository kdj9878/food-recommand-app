package com.recommendfood.backend.member.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.fasterxml.jackson.databind.ObjectMapper;

@Testcontainers(disabledWithoutDocker = true)
class JapaneseConsentRegistrationMySqlIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");

    @TempDir
    Path migrations;

    private DriverManagerDataSource source;
    private JdbcTemplate jdbc;

    @BeforeEach
    void prepareCurrentPolicies() throws Exception {
        source = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        var baseline = Flyway.configure().dataSource(source).cleanDisabled(false).target("31").load();
        baseline.clean();
        baseline.migrate();
        for (var file : new String[] {"V40__register_2026_12_21_privacy_policy.sql",
                "V41__add_japanese_update_translations.sql", "V42__add_consent_document_presentations.sql",
                "V43__register_japanese_consent_translations.sql"}) {
            try (var input = new ClassPathResource("db/migration/" + file).getInputStream()) {
                Files.copy(input, migrations.resolve(file));
            }
        }
        flyway("42").migrate();
        jdbc = new JdbcTemplate(source);
    }

    @Test
    @DisplayName("V43은 게시 manifest의 번역 6종을 등록하고 기존 정책·회원 동의를 보존한다")
    void registersPublishedDocumentsWithoutChangingExistingPoliciesOrConsents() throws Exception {
        jdbc.update("""
                insert into member_profiles (id, created_at, status, updated_at)
                values (unhex(repeat('ab',16)), '2026-12-01 00:00:00', 'ACTIVE', '2026-12-01 00:00:00')
                """);
        jdbc.update("""
                insert into member_consents (id, member_id, consent_document_id, decision, decided_at)
                select unhex(repeat('cd',16)), unhex(repeat('ab',16)), id, 'AGREED', '2026-12-01 00:00:00'
                from consent_documents where consent_type='SERVICE_TERMS' and document_version='2026-10-27'
                """);
        String policyQuery = "select hex(id), consent_type, document_version, title, required, "
                + "existing_member_confirmation_version, effective_at, content_url, content_hash, created_at from consent_documents order by id";
        String consentQuery = "select hex(id), hex(member_id), hex(consent_document_id), decision, decided_at, "
                + "presentation_locale, hex(document_translation_id) from member_consents order by id";
        var policies = jdbc.queryForList(policyQuery);
        var consents = jdbc.queryForList(consentQuery);

        assertThat(flyway("43").migrate().migrationsExecuted).isEqualTo(1);

        assertThat(jdbc.queryForList(policyQuery)).isEqualTo(policies);
        assertThat(jdbc.queryForList(consentQuery)).isEqualTo(consents);
        assertThat(jdbc.queryForObject("select count(*) from consent_document_translations", Integer.class)).isEqualTo(6);
        var manifest = new ObjectMapper().readTree(Path.of("../legal-site/public/legal/manifest.json").toFile());
        for (var document : manifest.get("documents")) {
            if (!"ja".equals(document.path("locale").asText())) continue;
            var row = jdbc.queryForMap("""
                    select t.locale, t.content_hash, p.document_version, p.content_hash as original_hash,
                           t.published_at <= utc_timestamp(6) as available
                    from consent_document_translations t join consent_documents p on p.id=t.consent_document_id
                    where t.content_url=?
                    """, document.get("versionUrl").asText());
            assertThat(row.get("locale")).isEqualTo("ja");
            assertThat(row.get("content_hash")).isEqualTo(document.get("sha256").asText());
            assertThat(row.get("original_hash")).isEqualTo(document.get("originalSha256").asText());
            assertThat(row.get("document_version")).isEqualTo(document.get("version").asText());
            assertThat(((Number) row.get("available")).intValue()).isEqualTo(1);
        }
        assertThat(flyway("43").migrate().migrationsExecuted).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"missing", "changed", "duplicate"})
    @DisplayName("원문 누락·해시 불일치·번역 충돌 시 부분 적재 없이 등록을 거부한다")
    void rejectsUnexpectedPublicationStateAtomically(String fault) {
        if (fault.equals("missing")) {
            // 다른 번역이 먼저 검증되더라도 마지막 기준 문서 누락 시 전체 쓰기 차단
            jdbc.update("delete from consent_documents where consent_type='CRASH_DIAGNOSTICS' and document_version='2026-10-27'");
        } else if (fault.equals("changed")) {
            jdbc.update("update consent_documents set content_hash=repeat('f',64) where consent_type='CRASH_DIAGNOSTICS' and document_version='2026-10-27'");
        } else {
            jdbc.update("""
                    insert into consent_document_translations (id,consent_document_id,locale,title,content_url,content_hash,published_at)
                    select unhex(repeat('ef',16)),id,'ja','既存文書','https://example.test/existing',repeat('b',64),?
                    from consent_documents where consent_type='CRASH_DIAGNOSTICS' and document_version='2026-10-27'
                    """, java.sql.Timestamp.from(Instant.parse("2026-12-01T00:00:00Z")));
        }
        var before = jdbc.queryForList("select hex(id), content_url, content_hash from consent_document_translations");
        assertThatThrownBy(() -> flyway("43").migrate()).isInstanceOf(org.flywaydb.core.api.FlywayException.class);
        assertThat(jdbc.queryForList("select hex(id), content_url, content_hash from consent_document_translations")).isEqualTo(before);
    }

    private Flyway flyway(String target) {
        return Flyway.configure().dataSource(source).locations("filesystem:" + migrations.toAbsolutePath())
                .ignoreMigrationPatterns("*:missing").target(target).load();
    }
}
