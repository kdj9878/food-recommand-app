package com.recommendfood.backend.food.internal.repository;

import static org.assertj.core.api.Assertions.*;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class MukbangModerationMigrationMySqlIntegrationTest {
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");
    JdbcTemplate jdbc;

    @BeforeEach
    void migrateLegacyVideos() {
        var source = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        jdbc = new JdbcTemplate(source);
        jdbc.execute("drop table if exists mukbang_videos");
        jdbc.execute("""
            create table mukbang_videos (
                id bigint primary key, food_id bigint not null, video_id varchar(30) not null,
                title varchar(300) not null, uploaded_at datetime(6) not null, likes bigint, views bigint not null,
                unique key uk_mukbang_video_food_video_id (food_id,video_id),
                key idx_mukbang_video_food_uploaded (food_id,uploaded_at,id),
                key idx_mukbang_video_food_likes (food_id,likes,id),
                key idx_mukbang_video_food_views (food_id,views,id))
            """);
        jdbc.update("insert into mukbang_videos values (1,1,'existing','preserved','2026-12-01 00:00:00',10,100)");
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V38__add_mukbang_video_moderation.sql"))
                .execute(source);
    }

    @Test
    void preservesExistingRowsAsUnreviewedAndUnknownAndRebuildsSortIndexes() {
        var row = jdbc.queryForMap("select * from mukbang_videos where id=1");
        assertThat(row.get("title")).isEqualTo("preserved");
        assertThat(row.get("review_status")).isEqualTo("PENDING");
        assertThat(row.get("youtube_age_restriction")).isEqualTo("UNKNOWN");
        assertThat(row.get("safety_checked_at")).isNull();
        assertThat(row.get("version")).isEqualTo(0L);
        for (var sort : List.of("uploaded", "likes", "views")) {
            var columns = jdbc.queryForList("""
                select column_name from information_schema.statistics
                where table_schema=database() and table_name='mukbang_videos' and index_name=? order by seq_in_index
                """, String.class, "idx_mukbang_video_food_" + sort);
            assertThat(columns).containsExactly("food_id", "review_status", "youtube_age_restriction",
                    sort.equals("uploaded") ? "uploaded_at" : sort, "id");
        }
    }

    @Test
    void automaticScreeningMigrationPreservesManualStateAndRequiresActualEvidence() {
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V39__add_mukbang_automatic_screening.sql"))
                .execute(jdbc.getDataSource());
        assertThat(jdbc.queryForObject("select screening_status from mukbang_videos where id=1", String.class)).isEqualTo("HOLD");
        assertThat(jdbc.queryForObject("select review_status from mukbang_videos where id=1", String.class)).isEqualTo("PENDING");
        assertThatThrownBy(() -> jdbc.update("update mukbang_videos set screening_status='PASS' where id=1"))
                .isInstanceOf(DataAccessException.class);
        jdbc.update("""
            update mukbang_videos set youtube_age_restriction='NOT_RESTRICTED',
              safety_checked_at='2026-12-19 00:00:00', strict_search_matched_at='2026-12-19 00:00:00',
              strict_search_query='밥 먹방', screening_status='PASS' where id=1
            """);
        assertThatThrownBy(() -> jdbc.update("update mukbang_videos set strict_search_query=' ' where id=1"))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("update mukbang_videos set screening_status='pass' where id=1"))
                .isInstanceOf(DataAccessException.class);
        assertThat(jdbc.queryForList("""
            select column_name from information_schema.statistics where table_schema=database()
              and table_name='mukbang_videos' and index_name='idx_mukbang_video_food_views' order by seq_in_index
            """, String.class)).containsExactly("food_id", "youtube_age_restriction", "views", "id");
    }

    @Test
    void generatedOperatorSqlRequiresCurrentVersionAndPreservesUnicodeEvidence() throws Exception {
        jdbc.update("update mukbang_videos set youtube_age_restriction='NOT_RESTRICTED', safety_checked_at='2026-12-19 00:00:00' where id=1");
        var command = new ProcessBuilder("python3", "../scripts/review_mukbang_video.py", "--row-id", "1",
                "--expected-version", "0", "--decision", "APPROVED", "--note", "영상 검수 완료").start();
        byte[] sql = command.getInputStream().readAllBytes();
        assertThat(command.waitFor()).isZero();
        new ResourceDatabasePopulator(new org.springframework.core.io.ByteArrayResource(sql))
                .execute(jdbc.getDataSource());
        assertThat(jdbc.queryForObject("select review_status from mukbang_videos where id=1", String.class))
                .isEqualTo("APPROVED");
        assertThat(jdbc.queryForObject("select review_note from mukbang_videos where id=1", String.class))
                .isEqualTo("영상 검수 완료");
        assertThat(jdbc.queryForObject("select version from mukbang_videos where id=1", Long.class)).isEqualTo(1L);
        new ResourceDatabasePopulator(new org.springframework.core.io.ByteArrayResource(sql))
                .execute(jdbc.getDataSource());
        assertThat(jdbc.queryForObject("select version from mukbang_videos where id=1", Long.class)).isEqualTo(1L);
    }

    @Test
    void rejectsUnsafeApprovalsAndInvalidEnumsAndAllowsCheckedApproval() {
        for (String update : List.of("review_status='APPROVED'", "review_status='approved'",
                "review_status='invalid'", "youtube_age_restriction='SAFE'")) {
            assertThatThrownBy(() -> jdbc.update("update mukbang_videos set " + update + " where id=1"))
                    .isInstanceOf(DataAccessException.class);
        }
        jdbc.update("""
            update mukbang_videos set youtube_age_restriction='NOT_RESTRICTED',
              safety_checked_at='2026-12-19 00:00:00', reviewed_at='2026-12-19 00:00:00',
              review_note='reviewed', review_status='APPROVED', version=version+1 where id=1 and version=0
            """);
        assertThat(jdbc.queryForObject("select review_status from mukbang_videos where id=1", String.class))
                .isEqualTo("APPROVED");
        assertThat(jdbc.update("update mukbang_videos set review_status='BLOCKED',version=version+1 where id=1 and version=0"))
                .isZero();
        assertThatThrownBy(() -> jdbc.update("update mukbang_videos set youtube_age_restriction='RESTRICTED' where id=1"))
                .isInstanceOf(DataAccessException.class);
    }
}
