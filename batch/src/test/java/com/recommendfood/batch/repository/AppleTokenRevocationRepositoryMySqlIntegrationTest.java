package com.recommendfood.batch.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.ByteBuffer;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class AppleTokenRevocationRepositoryMySqlIntegrationTest {
    private static final Instant NOW = Instant.parse("2026-10-20T00:00:00Z");
    private static final UUID DUE_JOB_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID FUTURE_JOB_ID =
            UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID MEMBER_ID =
            UUID.fromString("33333333-3333-3333-3333-333333333333");

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.4")
    ).withDatabaseName("apple_token_revocation_repository_test");

    private JdbcTemplate jdbcTemplate;
    private AppleTokenRevocationRepository repository;
    private TransactionTemplate transactionTemplate;

    @BeforeEach
    void setUp() {
        var dataSource = new DriverManagerDataSource(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword()
        );
        jdbcTemplate = new JdbcTemplate(dataSource);
        repository = new AppleTokenRevocationRepository(
                new NamedParameterJdbcTemplate(dataSource)
        );
        transactionTemplate = new TransactionTemplate(
                new DataSourceTransactionManager(dataSource)
        );
        jdbcTemplate.execute("drop table if exists apple_token_revocation_jobs");
        jdbcTemplate.execute("""
                create table apple_token_revocation_jobs (
                    id binary(16) not null primary key,
                    member_id binary(16) not null,
                    encrypted_refresh_token varbinary(2048) not null,
                    encryption_iv binary(12) not null,
                    key_version varchar(50) not null,
                    status varchar(20) not null,
                    attempt_count int not null,
                    next_attempt_at datetime(6) null,
                    last_attempt_at datetime(6) null,
                    created_at datetime(6) not null,
                    updated_at datetime(6) not null,
                    key idx_apple_token_revocation_due (status, next_attempt_at, id)
                ) engine=InnoDB
                """);
        insert(DUE_JOB_ID, NOW);
        insert(FUTURE_JOB_ID, NOW.plusSeconds(1));
    }

    @DisplayName("MySQL에서 실행 가능한 작업을 조회하고 잠금 뒤 실패 상태를 갱신한다")
    @Test
    void findsLocksAndUpdatesDueJob() {
        assertThat(repository.findDueJobIds(NOW, 20)).containsExactly(DUE_JOB_ID);

        transactionTemplate.executeWithoutResult(status -> {
            var task = repository.findByIdForUpdate(DUE_JOB_ID).orElseThrow();
            assertThat(task.memberId()).isEqualTo(MEMBER_ID);
            assertThat(task.ciphertext()).containsExactly(1, 2, 3);
            assertThat(task.iv()).hasSize(12);
            repository.recordFailure(
                    DUE_JOB_ID,
                    1,
                    "PENDING",
                    NOW,
                    NOW.plusSeconds(60)
            );
        });

        assertThat(jdbcTemplate.queryForObject(
                "select attempt_count from apple_token_revocation_jobs where id = ?",
                Integer.class,
                bytes(DUE_JOB_ID)
        )).isOne();
        assertThat(repository.deleteById(DUE_JOB_ID)).isOne();
        assertThat(repository.findDueJobIds(NOW.plusSeconds(120), 20))
                .containsExactly(FUTURE_JOB_ID);
    }

    private void insert(UUID id, Instant nextAttemptAt) {
        jdbcTemplate.update(
                """
                insert into apple_token_revocation_jobs (
                    id, member_id, encrypted_refresh_token, encryption_iv, key_version,
                    status, attempt_count, next_attempt_at, created_at, updated_at
                ) values (?, ?, ?, ?, 'v1', 'PENDING', 0, ?, ?, ?)
                """,
                bytes(id),
                bytes(MEMBER_ID),
                new byte[]{1, 2, 3},
                new byte[12],
                Timestamp.from(nextAttemptAt),
                Timestamp.from(NOW),
                Timestamp.from(NOW)
        );
    }

    private byte[] bytes(UUID value) {
        return ByteBuffer.allocate(16)
                .putLong(value.getMostSignificantBits())
                .putLong(value.getLeastSignificantBits())
                .array();
    }
}
