package com.recommendfood.backend.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class PrivacySupportAuditMySqlIntegrationTest {
    private static final String MEMBER = "00000000-0000-4000-8000-000000000001";
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withUsername("migration").withPassword("test-password");
    static DriverManagerDataSource source;
    static DriverManagerDataSource operator;
    static JdbcTemplate jdbc;

    @BeforeAll
    static void migrate() {
        source = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        // 운영 카탈로그 원문이 필요한 게시 SQL은 전용 게시 테스트에서 검증
        Flyway.configure().dataSource(source).locations("classpath:db/migration").target("31").load().migrate();
        jdbc = new JdbcTemplate(source);
        var root = new JdbcTemplate(new DriverManagerDataSource(MYSQL.getJdbcUrl(), "root", MYSQL.getPassword()));
        root.execute("CREATE USER 'support_test'@'%' IDENTIFIED BY 'test-only-password'");
        root.execute("GRANT EXECUTE ON PROCEDURE test.privacy_support_read TO 'support_test'@'%'");
        operator = new DriverManagerDataSource(MYSQL.getJdbcUrl(), "support_test", "test-only-password");
        jdbc.update("""
                INSERT INTO member_profiles(id, birth_year, gender, status, created_at, updated_at)
                VALUES(UUID_TO_BIN(?), 1990, 'F', 'ACTIVE', '2026-01-01', '2026-01-01')
                """, MEMBER);
        jdbc.update("""
                INSERT INTO member_consents(id, decided_at, decision, consent_document_id, member_id)
                SELECT UUID_TO_BIN('00000000-0000-4000-8000-000000000010'), '2026-01-01', 'DECLINED', id, UUID_TO_BIN(?)
                FROM consent_documents ORDER BY id LIMIT 1
                """, MEMBER);
        jdbc.update("""
                INSERT INTO food_search_sessions(id, category_codes, condition_fingerprint, cuisine_type_codes,
                    member_id, normalized_query, query, result_count, searched_at, tag_codes)
                VALUES(UUID_TO_BIN('00000000-0000-4000-8000-000000000020'), '', 'test-fingerprint', '',
                    UUID_TO_BIN(?), 'private search', 'private search', 3, '2026-01-01', '')
                """, MEMBER);
    }

    @BeforeEach
    void clearAudit() {
        jdbc.execute("TRUNCATE TABLE privacy_access_audit");
    }

    @Test
    void operatorCanOnlyUseAuditedScopesAndCannotEraseCommittedEvidence() throws Exception {
        try (var connection = operator.getConnection()) {
            connection.setAutoCommit(false);
            var result = read(connection, MEMBER, "profile", "SUPPORT-1");
            assertThat(result).hasSize(2);
            assertThat(result.get(1)).contains("1990", "ACTIVE").doesNotContain("sso", "token");
            connection.rollback();
            assertThat(read(connection, MEMBER, "consents", "SUPPORT-2"))
                    .hasSize(2).anyMatch(row -> row.contains("DECLINED"));
            assertThat(read(connection, MEMBER, "activity", "SUPPORT-3"))
                    .hasSize(2).anyMatch(row -> row.contains("resultCount"))
                    .allMatch(row -> !row.contains("private search"));
            assertThat(read(connection, "00000000-0000-4000-8000-000000000002", "profile", "SUPPORT-4"))
                    .hasSize(1);
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM privacy_access_audit", Integer.class)).isEqualTo(4);
        assertThat(jdbc.queryForList("SELECT actor FROM privacy_access_audit", String.class))
                .allMatch(actor -> actor.startsWith("support_test@"));
        var support = new JdbcTemplate(operator);
        for (String sql : List.of("SELECT * FROM member_profiles", "SELECT * FROM privacy_access_audit",
                "DELETE FROM privacy_access_audit", "CALL privacy_audit_export(0)", "CALL privacy_audit_prune(999,400)")) {
            assertThatThrownBy(() -> support.execute(sql)).isInstanceOf(Exception.class);
        }
    }

    @Test
    void rejectsInvalidInputsAndDoesNotReturnDataWhenAuditInsertFails() throws Exception {
        try (var connection = operator.getConnection()) {
            for (String[] input : List.of(new String[]{"invalid", "profile", "SUPPORT-1"},
                    new String[]{MEMBER, "PROFILE", "SUPPORT-1"},
                    new String[]{MEMBER, "other", "SUPPORT-1"},
                    new String[]{MEMBER, "profile", "contains-personal-info@example.com"},
                    new String[]{null, "profile", "SUPPORT-1"},
                    new String[]{MEMBER, null, "SUPPORT-1"},
                    new String[]{MEMBER, "profile", null})) {
                assertThatThrownBy(() -> read(connection, input[0], input[1], input[2])).isInstanceOf(SQLException.class);
            }
            assertThat(jdbc.queryForObject("SELECT count(*) FROM privacy_access_audit", Integer.class)).isZero();
            jdbc.execute("RENAME TABLE privacy_access_audit TO unavailable_audit");
            try {
                assertThatThrownBy(() -> read(connection, MEMBER, "profile", "SUPPORT-1"))
                        .isInstanceOf(SQLException.class);
            } finally {
                jdbc.execute("RENAME TABLE unavailable_audit TO privacy_access_audit");
            }
            assertThat(read(connection, MEMBER, "profile", "SUPPORT-1")).hasSize(2);
        }
    }

    @Test
    void exportsInOrderAndPrunesOnlyExpiredAcknowledgedRecords() throws Exception {
        try (var connection = operator.getConnection()) {
            read(connection, MEMBER, "profile", "SUPPORT-1");
            read(connection, MEMBER, "profile", "SUPPORT-2");
            read(connection, MEMBER, "profile", "SUPPORT-3");
        }
        jdbc.update("UPDATE privacy_access_audit SET occurred_at='2000-01-01' WHERE id IN (1,2)");
        assertThat(call(source, "CALL privacy_audit_export(1)")).hasSize(2);
        assertThat(call(source, "CALL privacy_audit_export(3)")).isEmpty();
        assertThatThrownBy(() -> call(source, "CALL privacy_audit_export(-1)")).isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> call(source, "CALL privacy_audit_export(NULL)")).isInstanceOf(SQLException.class);
        for (String parameters : List.of("3,30", "-1,400", "NULL,400", "3,NULL")) {
            assertThatThrownBy(() -> call(source, "CALL privacy_audit_prune(" + parameters + ")"))
                    .isInstanceOf(SQLException.class);
        }
        call(source, "CALL privacy_audit_prune(1,400)");
        assertThat(jdbc.queryForList("SELECT id FROM privacy_access_audit ORDER BY id", Long.class))
                .containsExactly(2L, 3L);
        call(source, "CALL privacy_audit_prune(3,731)");
        assertThat(jdbc.queryForList("SELECT id FROM privacy_access_audit ORDER BY id", Long.class)).containsExactly(3L);
    }

    @Test
    void concurrentReadsLeaveCompleteOrderedEvidence() throws Exception {
        try (var executor = Executors.newFixedThreadPool(4)) {
            var futures = new ArrayList<java.util.concurrent.Future<?>>();
            for (int i = 0; i < 12; i++) {
                futures.add(executor.submit(() -> {
                    try (var connection = operator.getConnection()) {
                        read(connection, MEMBER, "profile", "SUPPORT-CONCURRENT");
                    } catch (SQLException error) {
                        throw new IllegalStateException(error);
                    }
                }));
            }
            for (var future : futures) future.get();
        }
        assertThat(call(source, "CALL privacy_audit_export(0)")).hasSize(12);
        assertThat(jdbc.queryForList("SELECT id FROM privacy_access_audit ORDER BY id", Long.class))
                .containsExactly(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L, 10L, 11L, 12L);
    }

    private static List<String> read(Connection connection, String member, String scope, String ticket) throws SQLException {
        try (var statement = connection.prepareCall("CALL privacy_support_read(?,?,?)")) {
            statement.setString(1, member);
            statement.setString(2, scope);
            statement.setString(3, ticket);
            return results(statement, statement.execute());
        }
    }

    private static List<String> call(DriverManagerDataSource dataSource, String sql) throws SQLException {
        try (var connection = dataSource.getConnection(); var statement = connection.prepareCall(sql)) {
            return results(statement, statement.execute());
        }
    }

    private static List<String> results(java.sql.CallableStatement statement, boolean available) throws SQLException {
        var values = new ArrayList<String>();
        while (available || statement.getUpdateCount() != -1) {
            if (available) {
                try (var rows = statement.getResultSet()) {
                    while (rows.next()) values.add(rows.getString(1));
                }
            }
            available = statement.getMoreResults();
        }
        return values;
    }
}
