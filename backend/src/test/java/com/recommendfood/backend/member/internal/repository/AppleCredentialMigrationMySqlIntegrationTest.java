package com.recommendfood.backend.member.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Instant;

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

    @DisplayName("Flyway V4는 Apple credential 스키마와 회원 삭제 cascade를 생성한다")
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
                .load()
                .migrate();
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);

        assertThat(columnType(jdbcTemplate, "member_id")).isEqualTo("binary(16)");
        assertThat(columnType(jdbcTemplate, "encrypted_refresh_token")).isEqualTo("varbinary(2048)");
        assertThat(columnType(jdbcTemplate, "encryption_iv")).isEqualTo("binary(12)");
        assertThat(columnType(jdbcTemplate, "key_version")).isEqualTo("varchar(50)");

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

    private String columnType(JdbcTemplate jdbcTemplate, String columnName) {
        return jdbcTemplate.queryForObject(
                """
                select column_type
                from information_schema.columns
                where table_schema = database()
                  and table_name = 'member_apple_credentials'
                  and column_name = ?
                """,
                String.class,
                columnName
        );
    }
}
