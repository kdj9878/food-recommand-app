package com.recommendfood.backend.member.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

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
class AppleCredentialMigrationMySqlIntegrationTest {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.4")
    ).withDatabaseName("apple_credential_migration_test");

    @DisplayName("Flyway는 Apple credential 스키마, 재암호화 인덱스와 새 필수 문서를 생성한다")
    @Test
    void createsAppleCredentialSchema() {
        var dataSource = new DriverManagerDataSource(
                MYSQL.getJdbcUrl(),
                MYSQL.getUsername(),
                MYSQL.getPassword()
        );
        Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration")
                .validateMigrationNaming(true)
                .target("8")
                .load()
                .migrate();
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);

        assertThat(columnType(jdbcTemplate, "member_apple_credentials", "member_id"))
                .isEqualTo("binary(16)");
        assertThat(columnType(jdbcTemplate, "member_apple_credentials", "encrypted_refresh_token"))
                .isEqualTo("varbinary(2048)");
        assertThat(columnType(jdbcTemplate, "member_apple_credentials", "encryption_iv"))
                .isEqualTo("binary(12)");
        assertThat(columnType(jdbcTemplate, "member_apple_credentials", "key_version"))
                .isEqualTo("varchar(50)");
        assertThat(indexColumns(
                jdbcTemplate,
                "member_apple_credentials",
                "idx_member_apple_credential_key_version"
        )).containsExactly("key_version", "member_id");
        assertThat(columnType(jdbcTemplate, "apple_token_revocation_jobs", "member_id"))
                .isEqualTo("binary(16)");
        assertThat(columnType(jdbcTemplate, "apple_token_revocation_jobs", "encrypted_refresh_token"))
                .isEqualTo("varbinary(2048)");
        assertThat(columnType(jdbcTemplate, "apple_token_revocation_jobs", "next_attempt_at"))
                .isEqualTo("datetime(6)");
        assertThat(indexColumns(
                jdbcTemplate,
                "apple_token_revocation_jobs",
                "idx_apple_token_revocation_due"
        )).containsExactly("status", "next_attempt_at", "id");
        assertThat(referencedColumnCount(jdbcTemplate, "apple_token_revocation_jobs")).isZero();
        assertThat(jdbcTemplate.queryForObject(
                """
                select count(*)
                from consent_documents
                where document_version = '2026-11-21'
                  and consent_type in ('SERVICE_TERMS', 'PRIVACY_PROCESSING')
                """,
                Integer.class
        )).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject(
                """
                select date_format(effective_at, '%Y-%m-%d %H:%i:%s.%f')
                from consent_documents
                where consent_type = 'SERVICE_TERMS'
                  and document_version = '2026-11-21'
                """,
                String.class
        )).isEqualTo("2026-11-20 15:00:00.000000");
        assertThat(jdbcTemplate.queryForObject(
                """
                select existing_member_confirmation_version
                from consent_documents
                where consent_type = 'SERVICE_TERMS'
                  and document_version = '2026-11-21'
                """,
                String.class
        )).isEqualTo("2026-11-21");
        assertThat(jdbcTemplate.queryForObject(
                """
                select content_hash
                from consent_documents
                where consent_type = 'PRIVACY_PROCESSING'
                  and document_version = '2026-11-21'
                """,
                String.class
        )).isEqualTo("362212c61b31982d1cae339d16b56bb89fccf244450fbce82ca4a2871c6c8eb8");

        byte[] memberId = new byte[16];
        memberId[15] = 1;
        Timestamp now = Timestamp.from(Instant.parse("2026-09-13T00:00:00Z"));
        jdbcTemplate.update(
                "insert into member_profiles (id, created_at, status, updated_at) values (?, ?, 'ACTIVE', ?)",
                memberId,
                now,
                now
        );
        jdbcTemplate.update(
                """
                insert into member_apple_credentials (
                    member_id, encrypted_refresh_token, encryption_iv, key_version, created_at, updated_at
                ) values (?, ?, ?, ?, ?, ?)
                """,
                memberId,
                new byte[]{1, 2, 3},
                new byte[12],
                "v1",
                now,
                now
        );

        jdbcTemplate.update("delete from member_profiles where id = ?", memberId);

        Integer credentialCount = jdbcTemplate.queryForObject(
                "select count(*) from member_apple_credentials where member_id = ?",
                Integer.class,
                memberId
        );
        assertThat(credentialCount).isZero();
    }

    private String columnType(JdbcTemplate jdbcTemplate, String tableName, String columnName) {
        return jdbcTemplate.queryForObject(
                """
                select column_type
                from information_schema.columns
                where table_schema = database()
                  and table_name = ?
                  and column_name = ?
                """,
                String.class,
                tableName,
                columnName
        );
    }

    private List<String> indexColumns(JdbcTemplate jdbcTemplate, String tableName, String indexName) {
        return jdbcTemplate.queryForList(
                """
                select column_name
                from information_schema.statistics
                where table_schema = database()
                  and table_name = ?
                  and index_name = ?
                order by seq_in_index
                """,
                String.class,
                tableName,
                indexName
        );
    }

    private int referencedColumnCount(JdbcTemplate jdbcTemplate, String tableName) {
        return jdbcTemplate.queryForObject(
                """
                select count(*)
                from information_schema.key_column_usage
                where table_schema = database()
                  and table_name = ?
                  and referenced_table_name is not null
                """,
                Integer.class,
                tableName
        );
    }
}
