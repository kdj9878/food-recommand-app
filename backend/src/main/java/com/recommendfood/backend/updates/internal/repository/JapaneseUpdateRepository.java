package com.recommendfood.backend.updates.internal.repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Calendar;
import java.util.TimeZone;
import org.springframework.jdbc.core.SqlTypeValue;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** 일본어 검수본이 있는 게시물만 페이지 경계 전에 선택하는 저장소. */
@Repository
public class JapaneseUpdateRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public JapaneseUpdateRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 일본어 게시물과 순서가 있는 변경 설명을 일괄 조회한다.
     *
     * @param asOf 첫 페이지의 공개 기준 시각
     * @param before 직전 페이지 마지막 시각. 첫 페이지는 null
     * @param id 직전 페이지 마지막 ID. 첫 페이지는 0
     * @param limit 다음 페이지 존재 확인을 포함한 조회 개수
     * @return 공개 시각·ID 내림차순 일본어 게시물. 번역이 없으면 빈 목록
     */
    public List<EntryText> findPublished(Instant asOf, Instant before, long id, int limit) {
        var parameters = new MapSqlParameterSource().addValue("asOf", timestamp(asOf), java.sql.Types.TIMESTAMP)
                .addValue("limit", limit);
        String position = "";
        if (before != null) {
            position = " AND (u.published_at < :before OR (u.published_at = :before AND u.id < :id))";
            parameters.addValue("before", timestamp(before), java.sql.Types.TIMESTAMP).addValue("id", id);
        }
        var heads = jdbc.query("""
                SELECT u.id, t.title, u.app_version, u.published_at
                FROM service_updates u JOIN service_update_translations t ON t.update_id=u.id AND t.locale='ja'
                WHERE u.published_at <= :asOf
                """ + position + " ORDER BY u.published_at DESC, u.id DESC LIMIT :limit", parameters,
                (row, index) -> new EntryText(row.getLong("id"), row.getString("title"),
                        row.getString("app_version"), row.getTimestamp("published_at", utcCalendar()).toInstant(), List.of()));
        if (heads.isEmpty()) return List.of();
        var changes = new HashMap<Long, List<ChangeText>>();
        jdbc.query("""
                SELECT update_id, category, description FROM service_update_translation_changes
                WHERE locale='ja' AND update_id IN (:ids) ORDER BY update_id, change_order
                """, new MapSqlParameterSource("ids", heads.stream().map(EntryText::id).toList()),
                (org.springframework.jdbc.core.RowCallbackHandler) row -> changes
                        .computeIfAbsent(row.getLong("update_id"), key -> new ArrayList<>())
                        .add(new ChangeText(row.getString("category"), row.getString("description"))));
        return heads.stream().map(head -> new EntryText(head.id(), head.title(), head.appVersion(),
                head.publishedAt(), List.copyOf(changes.getOrDefault(head.id(), List.of())))).toList();
    }

    private static Calendar utcCalendar() {
        return Calendar.getInstance(TimeZone.getTimeZone("UTC"));
    }

    private static SqlTypeValue timestamp(Instant instant) {
        // DATETIME 바인딩이 JVM 기본 시간대에 따라 공개 경계를 이동시키지 않도록 UTC 지정
        return (statement, index, sqlType, typeName) -> statement.setTimestamp(index, Timestamp.from(instant), utcCalendar());
    }

    public record EntryText(long id, String title, String appVersion, Instant publishedAt, List<ChangeText> changes) { }
    public record ChangeText(String category, String description) { }
}
