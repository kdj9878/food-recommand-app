package com.recommendfood.batch.repository;

import java.nio.ByteBuffer;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.recommendfood.batch.records.AppleTokenRevocationTask;

/** Apple refresh token 철회 outbox JDBC 저장소. */
@Repository
public class AppleTokenRevocationRepository {
    private final NamedParameterJdbcTemplate jdbcTemplate;

    /** 이름 기반 SQL 파라미터를 사용하는 저장소를 생성한다. */
    public AppleTokenRevocationRepository(NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** 실행 시각이 지난 대기 작업 ID를 제한된 개수만큼 조회한다. */
    public List<UUID> findDueJobIds(Instant now, int limit) {
        return jdbcTemplate.query(
                """
                select id
                from apple_token_revocation_jobs
                where status = 'PENDING'
                  and next_attempt_at <= :now
                order by next_attempt_at, id
                limit :limit
                """,
                Map.of("now", Timestamp.from(now), "limit", limit),
                (resultSet, rowNumber) -> toUuid(resultSet.getBytes("id"))
        );
    }

    /** 지정한 작업을 쓰기 잠금으로 조회한다. */
    public Optional<AppleTokenRevocationTask> findByIdForUpdate(UUID id) {
        return jdbcTemplate.query(
                """
                select id, member_id, encrypted_refresh_token, encryption_iv,
                       key_version, status, attempt_count, next_attempt_at
                from apple_token_revocation_jobs
                where id = :id
                for update
                """,
                Map.of("id", toBytes(id)),
                (resultSet, rowNumber) -> new AppleTokenRevocationTask(
                        toUuid(resultSet.getBytes("id")),
                        toUuid(resultSet.getBytes("member_id")),
                        resultSet.getBytes("encrypted_refresh_token"),
                        resultSet.getBytes("encryption_iv"),
                        resultSet.getString("key_version"),
                        resultSet.getString("status"),
                        resultSet.getInt("attempt_count"),
                        resultSet.getTimestamp("next_attempt_at") == null
                                ? null
                                : resultSet.getTimestamp("next_attempt_at").toInstant()
                )
        ).stream().findFirst();
    }

    /** 성공한 철회 작업과 암호문을 삭제한다. */
    public int deleteById(UUID id) {
        return jdbcTemplate.update(
                "delete from apple_token_revocation_jobs where id = :id",
                Map.of("id", toBytes(id))
        );
    }

    /** 실패 횟수와 다음 실행 시각 또는 소진 상태를 기록한다. */
    public int recordFailure(
            UUID id,
            int attemptCount,
            String status,
            Instant attemptedAt,
            Instant nextAttemptAt
    ) {
        var parameters = new MapSqlParameterSource()
                .addValue("id", toBytes(id))
                .addValue("attemptCount", attemptCount)
                .addValue("status", status)
                .addValue("attemptedAt", Timestamp.from(attemptedAt))
                .addValue("nextAttemptAt", nextAttemptAt == null ? null : Timestamp.from(nextAttemptAt));
        return jdbcTemplate.update(
                """
                update apple_token_revocation_jobs
                set attempt_count = :attemptCount,
                    status = :status,
                    last_attempt_at = :attemptedAt,
                    next_attempt_at = :nextAttemptAt,
                    updated_at = :attemptedAt
                where id = :id
                """,
                parameters
        );
    }

    private byte[] toBytes(UUID value) {
        return ByteBuffer.allocate(16)
                .putLong(value.getMostSignificantBits())
                .putLong(value.getLeastSignificantBits())
                .array();
    }

    private UUID toUuid(byte[] value) {
        ByteBuffer buffer = ByteBuffer.wrap(value);
        return new UUID(buffer.getLong(), buffer.getLong());
    }
}
