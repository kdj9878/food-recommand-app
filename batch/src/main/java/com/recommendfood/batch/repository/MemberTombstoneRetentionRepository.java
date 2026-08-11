package com.recommendfood.batch.repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 보존기간이 지난 탈퇴 회원과 참조 Refresh Token을 물리 삭제한다.
 */
@Repository
public class MemberTombstoneRetentionRepository {

    private final NamedParameterJdbcTemplate jdbcTemplate;

    /**
     * 탈퇴 회원 tombstone 정리에 사용할 JDBC 저장소를 생성한다.
     *
     * @param jdbcTemplate 이름 기반 SQL 파라미터를 지원하는 JDBC 템플릿
     */
    public MemberTombstoneRetentionRepository(
            NamedParameterJdbcTemplate jdbcTemplate
    ) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 기준 시각보다 오래된 탈퇴 회원 ID를 오래된 순서로 조회한다.
     *
     * @param cutoff 삭제 대상에서 제외되는 보존 경계 시각
     * @param limit 조회할 최대 회원 수
     * @return 물리 삭제할 회원 ID 목록
     */
    public List<UUID> findExpiredMemberIds(Instant cutoff, int limit) {
        return jdbcTemplate.query(
                """
                select id
                from member_profiles
                where status = 'WITHDRAWN'
                  and withdrawn_at < :cutoff
                order by withdrawn_at asc, id asc
                limit :limit
                """,
                Map.of("cutoff", Timestamp.from(cutoff), "limit", limit),
                (resultSet, rowNumber) -> resultSet.getObject("id", UUID.class)
        );
    }

    /**
     * 지정한 회원의 Refresh Token 감사 레코드를 삭제한다.
     *
     * @param memberIds 물리 삭제할 회원 ID 목록
     * @return 삭제한 Refresh Token 행 수
     */
    public int deleteRefreshTokens(List<UUID> memberIds) {
        if (memberIds.isEmpty()) {
            // 빈 IN 절 생성을 피하는 무삭제 경로
            return 0;
        }
        return jdbcTemplate.update(
                "delete from member_refresh_tokens where member_id in (:memberIds)",
                Map.of("memberIds", memberIds)
        );
    }

    /**
     * 지정한 탈퇴 회원 tombstone을 물리 삭제한다.
     *
     * @param memberIds 물리 삭제할 회원 ID 목록
     * @return 삭제한 회원 행 수
     */
    public int deleteMembers(List<UUID> memberIds) {
        if (memberIds.isEmpty()) {
            // 빈 IN 절 생성을 피하는 무삭제 경로
            return 0;
        }
        return jdbcTemplate.update(
                """
                delete from member_profiles
                where status = 'WITHDRAWN'
                  and id in (:memberIds)
                """,
                Map.of("memberIds", memberIds)
        );
    }
}
