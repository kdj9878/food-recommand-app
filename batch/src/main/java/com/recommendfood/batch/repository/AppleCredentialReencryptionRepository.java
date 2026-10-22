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

import com.recommendfood.batch.records.AppleCredentialReencryptionTask;
import com.recommendfood.common.security.EncryptedAppleCredential;

/** Apple credential 키 버전 조회와 암호문 교체를 담당하는 JDBC 저장소. */
@Repository
public class AppleCredentialReencryptionRepository {
    private final NamedParameterJdbcTemplate jdbcTemplate;

    /** 이름 기반 SQL 파라미터를 사용하는 저장소를 생성한다. */
    public AppleCredentialReencryptionRepository(NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** 활성 키가 아닌 credential 회원 ID를 제한된 개수만큼 조회한다. */
    public List<UUID> findCandidateMemberIds(String activeKeyVersion, int limit) {
        return jdbcTemplate.query(
                """
                select member_id
                from member_apple_credentials
                where key_version <> :activeKeyVersion
                order by key_version, member_id
                limit :limit
                """,
                Map.of("activeKeyVersion", activeKeyVersion, "limit", limit),
                (resultSet, rowNumber) -> toUuid(resultSet.getBytes("member_id"))
        );
    }

    /** 지정한 회원의 credential을 쓰기 잠금으로 조회한다. */
    public Optional<AppleCredentialReencryptionTask> findByMemberIdForUpdate(UUID memberId) {
        return jdbcTemplate.query(
                """
                select member_id, encrypted_refresh_token, encryption_iv, key_version
                from member_apple_credentials
                where member_id = :memberId
                for update
                """,
                Map.of("memberId", toBytes(memberId)),
                (resultSet, rowNumber) -> new AppleCredentialReencryptionTask(
                        toUuid(resultSet.getBytes("member_id")),
                        new EncryptedAppleCredential(
                                resultSet.getBytes("encrypted_refresh_token"),
                                resultSet.getBytes("encryption_iv"),
                                resultSet.getString("key_version")
                        )
                )
        ).stream().findFirst();
    }

    /** 잠근 credential을 새 활성 키 암호문으로 교체한다. */
    public int updateCredential(
            UUID memberId,
            String expectedKeyVersion,
            EncryptedAppleCredential credential,
            Instant updatedAt
    ) {
        var parameters = new MapSqlParameterSource()
                .addValue("memberId", toBytes(memberId))
                .addValue("expectedKeyVersion", expectedKeyVersion)
                .addValue("ciphertext", credential.ciphertext())
                .addValue("iv", credential.iv())
                .addValue("keyVersion", credential.keyVersion())
                .addValue("updatedAt", Timestamp.from(updatedAt));
        return jdbcTemplate.update(
                """
                update member_apple_credentials
                set encrypted_refresh_token = :ciphertext,
                    encryption_iv = :iv,
                    key_version = :keyVersion,
                    updated_at = :updatedAt
                where member_id = :memberId
                  and key_version = :expectedKeyVersion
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
