package com.recommendfood.batch.repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 보존기간이 지난 Refresh Token 감사 레코드를 조회하고 물리 삭제한다.
 */
@Repository
public class MemberRefreshTokenRetentionRepository {

    private final NamedParameterJdbcTemplate jdbcTemplate;

    /**
     * Refresh Token 감사 레코드 정리에 사용할 JDBC 저장소를 생성한다.
     *
     * @param jdbcTemplate 이름 기반 SQL 파라미터를 지원하는 JDBC 템플릿
     */
    public MemberRefreshTokenRetentionRepository(
            NamedParameterJdbcTemplate jdbcTemplate
    ) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * family 전체가 보존 경계를 지난 Refresh Token ID를 오래된 순서로 조회한다.
     *
     * <p>{@code ACCOUNT_DELETED} 토큰이 있는 family는 탈퇴 tombstone 배치가 처리한다.
     * 다른 family는 모든 토큰의 만료·폐기 시각이 경계보다 과거일 때만 대상에 포함한다.</p>
     *
     * @param cutoff 삭제 대상에서 제외되는 보존 경계 시각
     * @param limit 조회할 최대 토큰 수
     * @return 물리 삭제할 Refresh Token ID 목록
     */
    public List<UUID> findExpiredTokenIds(Instant cutoff, int limit) {
        return jdbcTemplate.query(
                """
                select token.id
                from member_refresh_tokens token
                where not exists (
                    select 1
                    from member_refresh_tokens family
                    where family.token_family_id = token.token_family_id
                      and (
                          family.revocation_reason = 'ACCOUNT_DELETED'
                          or family.expires_at >= :cutoff
                          or family.revoked_at >= :cutoff
                      )
                )
                order by token.expires_at asc, token.id asc
                limit :limit
                """,
                Map.of("cutoff", Timestamp.from(cutoff), "limit", limit),
                (resultSet, rowNumber) -> resultSet.getObject("id", UUID.class)
        );
    }

    /**
     * 지정한 Refresh Token 감사 레코드를 물리 삭제한다.
     *
     * @param tokenIds 물리 삭제할 Refresh Token ID 목록
     * @return 삭제한 토큰 행 수
     */
    public int deleteTokens(List<UUID> tokenIds) {
        if (tokenIds.isEmpty()) {
            // 빈 IN 절 생성을 피하는 무삭제 경로
            return 0;
        }
        return jdbcTemplate.update(
                "delete from member_refresh_tokens where id in (:tokenIds)",
                Map.of("tokenIds", tokenIds)
        );
    }
}
