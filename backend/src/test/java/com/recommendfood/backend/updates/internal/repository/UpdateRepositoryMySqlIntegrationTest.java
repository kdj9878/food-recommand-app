package com.recommendfood.backend.updates.internal.repository;

import static org.assertj.core.api.Assertions.*;

import java.time.Instant;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.recommendfood.backend.updates.internal.application.UpdateService;

// 카탈로그 게시 원문 없이 조회 가능한 스키마까지 초기화
@DataJpaTest(properties = {"spring.flyway.enabled=true", "spring.flyway.target=31", "spring.jpa.hibernate.ddl-auto=validate"})
@org.springframework.context.annotation.Import(com.recommendfood.backend.common.MukbangModerationTestSchema.class)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
class UpdateRepositoryMySqlIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("update_test");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name", MYSQL::getDriverClassName);
    }

    @Autowired UpdateRepository repository;
    @Autowired JdbcTemplate jdbc;

    void insertUpdates() {
        // 실제 초기 내역은 전용 마이그레이션 테스트에서 검증하고 조회 경계 테스트는 독립 데이터 사용
        jdbc.update("delete from service_update_changes");
        jdbc.update("delete from service_updates");
        jdbc.update("""
                insert into service_updates (id, title, app_version, published_at) values
                  (1, '이전', '1.0.1', '2026-11-11 23:59:59.999999'),
                  (2, '서버 변경', null, '2026-11-12 00:00:00.000000'),
                  (3, '음식 추가', null, '2026-11-12 00:00:00.000000'),
                  (4, '예약', '1.0.3', '2026-11-12 00:00:00.000001')
                """);
        jdbc.update("""
                insert into service_update_changes (update_id, change_order, category, description) values
                (3, 1, 'FOOD', '음식 추가'), (3, 0, 'SERVER', '추천 개선')
                """);
    }

    @Test
    void migratedSchemaSupportsPublicationBoundaryTieBreakAndOrderedDetails() {
        insertUpdates();
        var now = Instant.parse("2026-11-12T00:00:00Z");
        var first = repository.findPublished(now, PageRequest.of(0, 2));
        assertThat(first).extracting(entry -> entry.getId()).containsExactly(3L, 2L);
        assertThat(first.getFirst().getAppVersion()).isNull();
        assertThat(first.getFirst().getChanges()).extracting(change -> change.getDescription())
                .containsExactly("추천 개선", "음식 추가");
        assertThat(repository.findBefore(now, now, 3, PageRequest.of(0, 2)))
                .extracting(entry -> entry.getId()).containsExactly(2L, 1L);
        assertThat(repository.findBefore(now, now.minusNanos(1000), 1, PageRequest.of(0, 2))).isEmpty();
        assertThat(repository.findPublished(now.minusNanos(1000), PageRequest.of(0, 20)))
                .extracting(entry -> entry.getId()).containsExactly(1L);
        assertThat(jdbc.queryForList("show index from service_updates where Key_name = 'idx_service_update_published'"))
                .extracting(row -> row.get("Column_name")).isEqualTo(List.of("published_at", "id"));
    }

    @Test
    void japanesePaginationFiltersBeforeLimitAndKeepsLanguageSpecificCursor() {
        insertUpdates();
        jdbc.update("INSERT INTO service_update_translations VALUES (1,'ja','以前'),(3,'ja','料理追加'),(4,'ja','予約')");
        jdbc.update("INSERT INTO service_update_translation_changes VALUES (3,'ja',1,'FOOD','料理追加'),(3,'ja',0,'SERVER','おすすめ改善')");
        var service = new UpdateService(repository, Clock.fixed(Instant.parse("2026-11-12T00:00:00Z"), ZoneOffset.UTC),
                new JapaneseUpdateRepository(new org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate(jdbc)));
        var language = com.recommendfood.common.localization.ContentLanguage.JAPANESE;
        var first = service.list(null, 1, language);
        assertThat(first.items()).extracting(UpdateService.UpdateItem::id).containsExactly(3L);
        assertThat(first.items().getFirst().title()).isEqualTo("料理追加");
        assertThat(first.items().getFirst().changes()).extracting(UpdateService.ChangeItem::description)
                .containsExactly("おすすめ改善", "料理追加");
        var last = service.list(first.nextCursor(), 1, language);
        assertThat(last.items()).extracting(UpdateService.UpdateItem::id).containsExactly(1L);
        assertThat(last.nextCursor()).isNull();
        assertThatThrownBy(() -> service.list(first.nextCursor(), 1)).isInstanceOf(IllegalArgumentException.class);
        var koreanCursor = service.list(null, 1).nextCursor();
        assertThatThrownBy(() -> service.list(koreanCursor, 1, language)).isInstanceOf(IllegalArgumentException.class);
        jdbc.update("DELETE FROM service_update_translation_changes");
        jdbc.update("DELETE FROM service_update_translations");
        assertThat(service.list(null, 20, language)).isEqualTo(new UpdateService.UpdatePage(List.of(), null));
    }

    @Test
    void japaneseSchemaRejectsOrphansOtherLanguagesAndInvalidText() {
        insertUpdates();
        assertThatThrownBy(() -> jdbc.update("INSERT INTO service_update_translations VALUES (999,'ja','不正')"))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO service_update_translations VALUES (3,'en','invalid')"))
                .isInstanceOf(org.springframework.dao.DataAccessException.class).hasStackTraceContaining("chk_update_translation_locale");
        assertThatThrownBy(() -> jdbc.update("INSERT INTO service_update_translations VALUES (3,'ja',' ')"))
                .isInstanceOf(org.springframework.dao.DataAccessException.class).hasStackTraceContaining("chk_update_translation_title");
        jdbc.update("INSERT INTO service_update_translations VALUES (3,'ja','料理追加')");
        assertThatThrownBy(() -> jdbc.update("INSERT INTO service_update_translation_changes VALUES (3,'ja',0,'OTHER','不正')"))
                .isInstanceOf(org.springframework.dao.DataAccessException.class).hasStackTraceContaining("chk_update_translation_category");
        assertThatThrownBy(() -> jdbc.update("INSERT INTO service_update_translation_changes VALUES (3,'ja',0,'FOOD',' ')"))
                .isInstanceOf(org.springframework.dao.DataAccessException.class).hasStackTraceContaining("chk_update_translation_description");
        assertThatThrownBy(() -> jdbc.update("INSERT INTO service_update_translation_changes VALUES (3,'ja',-1,'FOOD','不正')"))
                .isInstanceOf(org.springframework.dao.DataAccessException.class).hasStackTraceContaining("chk_update_translation_change_order");
    }

    @Test
    void rejectsInvalidCategoryAndOrphanChanges() {
        insertUpdates();
        assertThatThrownBy(() -> jdbc.update("""
                insert into service_update_changes values (3, 2, 'UNKNOWN', '잘못된 영역')
                """)).isInstanceOf(org.springframework.dao.DataAccessException.class)
                .hasStackTraceContaining("chk_service_update_category");
        assertThatThrownBy(() -> jdbc.update("""
                insert into service_update_changes values (999, 0, 'FOOD', '없는 내역')
                """)).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    @Test
    void release103AppearsFirstWithBuildNumberAndOrderedChanges() {
        var service = new UpdateService(repository,
                Clock.fixed(Instant.parse("2026-11-25T00:00:00Z"), ZoneOffset.UTC),
                new JapaneseUpdateRepository(new org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate(jdbc)));
        var page = service.list(null, 1);
        assertThat(page.items()).extracting(UpdateService.UpdateItem::appVersion).containsExactly("1.0.3");
        var release = page.items().getFirst();
        assertThat(release.title()).contains("빌드 14");
        assertThat(release.changes()).extracting(UpdateService.ChangeItem::category)
                .containsExactly("APP", "APP", "APP", "APP", "APP", "SERVER", "FOOD");
        assertThat(service.list(page.nextCursor(), 1).items())
                .extracting(UpdateService.UpdateItem::appVersion).containsExactly("1.0.2");
    }

    @Test
    void historicalVersionsAreImmediatelyAvailableThroughPagedServiceResponses() {
        var service = new UpdateService(repository,
                Clock.fixed(Instant.parse("2026-11-12T00:00:00Z"), ZoneOffset.UTC),
                new JapaneseUpdateRepository(new org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate(jdbc)));
        var page = service.list(null, 2);
        assertThat(page.items()).extracting(UpdateService.UpdateItem::appVersion)
                .containsExactly("1.0.2", "1.0.1");
        assertThat(page.items().getFirst().changes().getFirst().description()).contains("좌우");
        assertThat(page.items().get(1).changes()).extracting(UpdateService.ChangeItem::category).contains("SERVER");
        var last = service.list(page.nextCursor(), 2);
        assertThat(last.items()).extracting(UpdateService.UpdateItem::appVersion).containsExactly("1.0.0");
        assertThat(last.items().getFirst().changes()).extracting(UpdateService.ChangeItem::category).contains("FOOD");
        assertThat(last.nextCursor()).isNull();
    }
}
