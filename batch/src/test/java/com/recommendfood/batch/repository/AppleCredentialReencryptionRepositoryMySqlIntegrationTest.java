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

import com.recommendfood.common.security.EncryptedAppleCredential;

@Testcontainers
class AppleCredentialReencryptionRepositoryMySqlIntegrationTest {
    private static final Instant NOW = Instant.parse("2026-10-22T00:00:00Z");
    private static final UUID V1_MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID V2_MEMBER_ID =
            UUID.fromString("22222222-2222-2222-2222-222222222222");

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.4")
    ).withDatabaseName("apple_credential_reencryption_repository_test");

    private JdbcTemplate jdbcTemplate;
    private AppleCredentialReencryptionRepository repository;
    private TransactionTemplate transactionTemplate;

    @BeforeEach
    void setUp() {
        var dataSource = new DriverManagerDataSource(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword()
        );
        jdbcTemplate = new JdbcTemplate(dataSource);
        repository = new AppleCredentialReencryptionRepository(
                new NamedParameterJdbcTemplate(dataSource)
        );
        transactionTemplate = new TransactionTemplate(
                new DataSourceTransactionManager(dataSource)
        );
        jdbcTemplate.execute("drop table if exists member_apple_credentials");
        jdbcTemplate.execute("""
                create table member_apple_credentials (
                    member_id binary(16) not null primary key,
                    encrypted_refresh_token varbinary(2048) not null,
                    encryption_iv binary(12) not null,
                    key_version varchar(50) not null,
                    created_at datetime(6) not null,
                    updated_at datetime(6) not null,
                    key idx_member_apple_credential_key_version (key_version, member_id)
                ) engine=InnoDB
                """);
        insert(V1_MEMBER_ID, "v1");
        insert(V2_MEMBER_ID, "v2");
    }

    @DisplayName("MySQL에서 이전 키 credential을 조회하고 잠금 뒤 새 암호문으로 갱신한다")
    @Test
    void findsLocksAndUpdatesCredential() {
        assertThat(repository.findCandidateMemberIds("v2", 10))
                .containsExactly(V1_MEMBER_ID);

        var updatedCredential = new EncryptedAppleCredential(
                new byte[]{4, 5, 6}, new byte[12], "v2"
        );
        transactionTemplate.executeWithoutResult(status -> {
            var task = repository.findByMemberIdForUpdate(V1_MEMBER_ID).orElseThrow();
            assertThat(task.credential().keyVersion()).isEqualTo("v1");
            assertThat(repository.updateCredential(
                    V1_MEMBER_ID, "v1", updatedCredential, NOW.plusSeconds(1)
            )).isOne();
        });

        assertThat(repository.findCandidateMemberIds("v2", 10)).isEmpty();
        assertThat(jdbcTemplate.queryForObject(
                "select key_version from member_apple_credentials where member_id = ?",
                String.class,
                bytes(V1_MEMBER_ID)
        )).isEqualTo("v2");
        assertThat(repository.findByMemberIdForUpdate(UUID.randomUUID())).isEmpty();
    }

    private void insert(UUID memberId, String keyVersion) {
        jdbcTemplate.update(
                """
                insert into member_apple_credentials (
                    member_id, encrypted_refresh_token, encryption_iv, key_version,
                    created_at, updated_at
                ) values (?, ?, ?, ?, ?, ?)
                """,
                bytes(memberId),
                new byte[]{1, 2, 3},
                new byte[12],
                keyVersion,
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
