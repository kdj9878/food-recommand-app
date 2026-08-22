package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.batch.repository.MemberTombstoneRetentionRepository;

@JdbcTest
@Import({
        MemberTombstoneRetentionRepository.class,
        MemberTombstoneRetentionChunkService.class
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class MemberTombstoneRetentionDatabaseIntegrationTest {

    private static final Instant CUTOFF = Instant.parse("2026-05-13T00:00:00Z");
    private static final UUID EXPIRED_MEMBER_ID = UUID.fromString(
            "11111111-1111-1111-1111-111111111111"
    );
    private static final UUID BOUNDARY_MEMBER_ID = UUID.fromString(
            "22222222-2222-2222-2222-222222222222"
    );
    private static final UUID WITHDRAWN_89_DAYS_AGO_MEMBER_ID = UUID.fromString(
            "44444444-4444-4444-4444-444444444444"
    );
    private static final UUID ACTIVE_MEMBER_ID = UUID.fromString(
            "33333333-3333-3333-3333-333333333333"
    );

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    MemberTombstoneRetentionChunkService chunkService;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("""
                create table member_profiles (
                    id uuid primary key,
                    status varchar(20) not null,
                    withdrawn_at timestamp null
                )
                """);
        jdbcTemplate.execute("""
                create table member_refresh_tokens (
                    id uuid primary key,
                    member_id uuid not null,
                    constraint fk_refresh_member
                        foreign key (member_id) references member_profiles(id)
                )
                """);
        jdbcTemplate.execute("""
                create table member_deletion_blockers (
                    id uuid primary key,
                    member_id uuid not null,
                    constraint fk_blocker_member
                        foreign key (member_id) references member_profiles(id)
                )
                """);
        insertMember(EXPIRED_MEMBER_ID, "WITHDRAWN", CUTOFF.minusSeconds(1));
        insertMember(BOUNDARY_MEMBER_ID, "WITHDRAWN", CUTOFF);
        insertMember(
                WITHDRAWN_89_DAYS_AGO_MEMBER_ID,
                "WITHDRAWN",
                CUTOFF.plus(Duration.ofDays(1))
        );
        insertMember(ACTIVE_MEMBER_ID, "ACTIVE", null);
        jdbcTemplate.update(
                "insert into member_refresh_tokens (id, member_id) values (?, ?)",
                UUID.randomUUID(),
                EXPIRED_MEMBER_ID
        );
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.execute("drop table member_deletion_blockers");
        jdbcTemplate.execute("drop table member_refresh_tokens");
        jdbcTemplate.execute("drop table member_profiles");
    }

    @DisplayName("89일·정확히 90일은 보존하고 90일 초과 tombstone만 물리 삭제한다")
    @Test
    void deletesOnlyTombstonesOlderThanCutoff() {
        assertThat(chunkService.deleteChunk(CUTOFF, 10)).isEqualTo(1);

        assertThat(count("member_refresh_tokens", EXPIRED_MEMBER_ID)).isZero();
        assertThat(count("member_profiles", EXPIRED_MEMBER_ID)).isZero();
        assertThat(count("member_profiles", BOUNDARY_MEMBER_ID)).isOne();
        assertThat(count(
                "member_profiles",
                WITHDRAWN_89_DAYS_AGO_MEMBER_ID
        )).isOne();
        assertThat(count("member_profiles", ACTIVE_MEMBER_ID)).isOne();
        assertThat(chunkService.deleteChunk(CUTOFF, 10)).isZero();
    }

    @DisplayName("회원 삭제가 FK로 실패하면 선행 Refresh Token 삭제도 롤백한다")
    @Test
    void rollsBackRefreshTokenDeletionWhenMemberDeletionFails() {
        jdbcTemplate.update(
                "insert into member_deletion_blockers (id, member_id) values (?, ?)",
                UUID.randomUUID(),
                EXPIRED_MEMBER_ID
        );

        assertThatThrownBy(() -> chunkService.deleteChunk(CUTOFF, 10))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(count("member_refresh_tokens", EXPIRED_MEMBER_ID)).isOne();
        assertThat(count("member_profiles", EXPIRED_MEMBER_ID)).isOne();
    }

    private void insertMember(UUID id, String status, Instant withdrawnAt) {
        jdbcTemplate.update(
                "insert into member_profiles (id, status, withdrawn_at) values (?, ?, ?)",
                id,
                status,
                withdrawnAt == null ? null : Timestamp.from(withdrawnAt)
        );
    }

    private long count(String table, UUID memberId) {
        return jdbcTemplate.queryForObject(
                "select count(*) from " + table + " where "
                        + ("member_profiles".equals(table) ? "id" : "member_id")
                        + " = ?",
                Long.class,
                memberId
        );
    }
}
