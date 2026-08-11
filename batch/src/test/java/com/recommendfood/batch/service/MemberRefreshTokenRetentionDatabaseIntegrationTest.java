package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.batch.repository.MemberRefreshTokenRetentionRepository;

@JdbcTest
@Import({
        MemberRefreshTokenRetentionRepository.class,
        MemberRefreshTokenRetentionChunkService.class
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class MemberRefreshTokenRetentionDatabaseIntegrationTest {

    private static final Instant CUTOFF = Instant.parse("2026-05-13T00:00:00Z");
    private static final UUID EXPIRED_TOKEN_ID = id(1);
    private static final UUID EXPIRED_REVOKED_TOKEN_ID = id(2);
    private static final UUID BOUNDARY_TOKEN_ID = id(3);
    private static final UUID RECENT_TOKEN_ID = id(4);
    private static final UUID OLD_ROTATED_TOKEN_ID = id(5);
    private static final UUID NEW_FAMILY_TOKEN_ID = id(6);
    private static final UUID ACCOUNT_DELETED_TOKEN_ID = id(7);
    private static final UUID RECENTLY_REVOKED_TOKEN_ID = id(8);

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    MemberRefreshTokenRetentionChunkService chunkService;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("""
                create table member_refresh_tokens (
                    id uuid primary key,
                    token_family_id uuid not null,
                    expires_at timestamp not null,
                    revoked_at timestamp null,
                    revocation_reason varchar(30) null
                )
                """);
        insert(EXPIRED_TOKEN_ID, id(101), CUTOFF.minusSeconds(1), null, null);
        insert(
                EXPIRED_REVOKED_TOKEN_ID,
                id(102),
                CUTOFF.minus(Duration.ofDays(1)),
                CUTOFF.minusSeconds(1),
                "LOGOUT"
        );
        insert(BOUNDARY_TOKEN_ID, id(103), CUTOFF, null, null);
        insert(RECENT_TOKEN_ID, id(104), CUTOFF.plus(Duration.ofDays(1)), null, null);
        insert(
                OLD_ROTATED_TOKEN_ID,
                id(105),
                CUTOFF.minus(Duration.ofDays(30)),
                CUTOFF.minus(Duration.ofDays(30)),
                "ROTATED"
        );
        insert(NEW_FAMILY_TOKEN_ID, id(105), CUTOFF.plusSeconds(1), null, null);
        insert(
                ACCOUNT_DELETED_TOKEN_ID,
                id(106),
                CUTOFF.minus(Duration.ofDays(30)),
                CUTOFF.minus(Duration.ofDays(30)),
                "ACCOUNT_DELETED"
        );
        insert(
                RECENTLY_REVOKED_TOKEN_ID,
                id(107),
                CUTOFF.minus(Duration.ofDays(30)),
                CUTOFF,
                "SECURITY_RESET"
        );
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.execute("drop table member_refresh_tokens");
    }

    @DisplayName("family 전체가 90일을 초과한 감사 레코드만 물리 삭제한다")
    @Test
    void deletesOnlyFamiliesPastRetentionBoundary() {
        assertThat(chunkService.deleteChunk(CUTOFF, 100)).isEqualTo(2);

        assertThat(count(EXPIRED_TOKEN_ID)).isZero();
        assertThat(count(EXPIRED_REVOKED_TOKEN_ID)).isZero();
        assertThat(count(BOUNDARY_TOKEN_ID)).isOne();
        assertThat(count(RECENT_TOKEN_ID)).isOne();
        assertThat(count(OLD_ROTATED_TOKEN_ID)).isOne();
        assertThat(count(NEW_FAMILY_TOKEN_ID)).isOne();
        assertThat(count(ACCOUNT_DELETED_TOKEN_ID)).isOne();
        assertThat(count(RECENTLY_REVOKED_TOKEN_ID)).isOne();
        assertThat(chunkService.deleteChunk(CUTOFF, 100)).isZero();
    }

    private void insert(
            UUID tokenId,
            UUID familyId,
            Instant expiresAt,
            Instant revokedAt,
            String reason
    ) {
        jdbcTemplate.update(
                """
                insert into member_refresh_tokens (
                    id, token_family_id, expires_at, revoked_at, revocation_reason
                ) values (?, ?, ?, ?, ?)
                """,
                tokenId,
                familyId,
                Timestamp.from(expiresAt),
                revokedAt == null ? null : Timestamp.from(revokedAt),
                reason
        );
    }

    private long count(UUID tokenId) {
        return jdbcTemplate.queryForObject(
                "select count(*) from member_refresh_tokens where id = ?",
                Long.class,
                tokenId
        );
    }

    private static UUID id(long value) {
        return new UUID(0, value);
    }
}
