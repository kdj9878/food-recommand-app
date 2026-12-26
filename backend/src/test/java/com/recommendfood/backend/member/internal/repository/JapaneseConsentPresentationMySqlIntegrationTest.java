package com.recommendfood.backend.member.internal.repository;

import static org.assertj.core.api.Assertions.*;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.util.ReflectionTestUtils;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import com.recommendfood.backend.common.localization.ContentLanguageUnavailableException;
import com.recommendfood.backend.member.internal.application.ConsentDocumentPresentationService;
import com.recommendfood.backend.member.internal.domain.*;
import com.recommendfood.backend.common.MukbangModerationTestSchema;
import com.recommendfood.common.localization.ContentLanguage;

@DataJpaTest(properties = {"spring.flyway.enabled=true", "spring.flyway.target=31", "spring.jpa.hibernate.ddl-auto=validate"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(MukbangModerationTestSchema.class)
@Testcontainers(disabledWithoutDocker = true)
class JapaneseConsentPresentationMySqlIntegrationTest {
    private static final Instant NOW = Instant.parse("2026-12-13T00:00:00Z");
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4").withDatabaseName("japanese_consent_test");
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name", MYSQL::getDriverClassName);
    }
    @Autowired ConsentDocumentRepository documents;
    @Autowired ConsentDocumentTranslationRepository translations;
    @Autowired MemberProfileRepository members;
    @Autowired MemberConsentRepository consents;
    @Autowired TestEntityManager entityManager;
    @Autowired JdbcTemplate jdbc;

    @Test
    void publicationBoundaryAndImmutableMappingPreserveOriginalPolicy() {
        var document = document("ja-boundary");
        insert(document.getId(), NOW.plusSeconds(1), "ja", "b".repeat(64), "https://example.test/ja/v1");
        var before = new ConsentDocumentPresentationService(translations, Clock.fixed(NOW, ZoneOffset.UTC));
        assertThatThrownBy(() -> before.present(document, ContentLanguage.JAPANESE)).isInstanceOf(ContentLanguageUnavailableException.class);
        var service = new ConsentDocumentPresentationService(translations, Clock.fixed(NOW.plusSeconds(1), ZoneOffset.UTC));
        var translation = service.require(document, ContentLanguage.JAPANESE);
        assertThat(service.present(document, ContentLanguage.JAPANESE).id()).isEqualTo(document.getId());
        ReflectionTestUtils.setField(translation, "title", "수정 시도");
        entityManager.flush();
        entityManager.clear();
        assertThat(service.require(document, ContentLanguage.JAPANESE).getTitle()).isEqualTo("日本語の文書");
    }

    @Test
    void japaneseAuditReferencesExactPublishedCopyAndLegacyWritesRemainKorean() {
        var document = document("ja-audit");
        var other = document("ja-other");
        insert(document.getId(), NOW, "ja", "b".repeat(64), "https://example.test/ja/v1");
        var translation = translations.findByDocumentIdAndLocaleAndPublishedAtLessThanEqual(document.getId(), "ja", NOW).orElseThrow();
        var member = members.saveAndFlush(MemberProfile.create("google", "ja-test", null, null));
        consents.saveAndFlush(MemberConsent.record(member, document, MemberConsentDecision.AGREED, NOW, translation));
        var evidence = consents.findAll().getFirst();
        assertThat(evidence.getPresentationLocale()).isEqualTo("ja");
        assertThat(evidence.getTranslation().getContentHash()).isEqualTo("b".repeat(64));
        assertThatThrownBy(() -> jdbc.update("UPDATE member_consents SET consent_document_id=UNHEX(REPLACE(?,'-','')) WHERE presentation_locale='ja'", other.getId().toString()))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        jdbc.update("""
                INSERT INTO member_consents (id,member_id,consent_document_id,decision,decided_at)
                VALUES (UNHEX(REPLACE(?,'-','')),UNHEX(REPLACE(?,'-','')),UNHEX(REPLACE(?,'-','')),'DECLINED',?)
                """, UUID.randomUUID().toString(), member.getId().toString(), document.getId().toString(), java.time.LocalDateTime.ofInstant(NOW, ZoneOffset.UTC));
        entityManager.clear();
        assertThat(consents.findAll()).anySatisfy(consent -> {
            assertThat(consent.getPresentationLocale()).isEqualTo("ko");
            assertThat(consent.getTranslation()).isNull();
        });
    }

    @Test
    void schemaRejectsUnsupportedLocaleMalformedHashDuplicateCopyAndOrphan() {
        var document = document("ja-constraints");
        assertThatThrownBy(() -> insert(document.getId(), NOW, "en", "b".repeat(64), "https://example.test/ja/v1"))
                .isInstanceOf(org.springframework.dao.DataAccessException.class).hasStackTraceContaining("chk_consent_translation_locale");
        assertThatThrownBy(() -> insert(document.getId(), NOW, "ja", "B".repeat(64), "https://example.test/ja/v1"))
                .isInstanceOf(org.springframework.dao.DataAccessException.class).hasStackTraceContaining("chk_consent_translation_hash");
        assertThatThrownBy(() -> insert(document.getId(), NOW, "ja", "b".repeat(64), "http://example.test/ja/v1"))
                .isInstanceOf(org.springframework.dao.DataAccessException.class).hasStackTraceContaining("chk_consent_translation_url");
        assertThatThrownBy(() -> insert(UUID.randomUUID(), NOW, "ja", "b".repeat(64), "https://example.test/ja/v1"))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        insert(document.getId(), NOW, "ja", "b".repeat(64), "https://example.test/ja/v1");
        assertThatThrownBy(() -> insert(document.getId(), NOW, "ja", "c".repeat(64), "https://example.test/ja/v2"))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    private ConsentDocument document(String version) {
        return documents.saveAndFlush(ConsentDocument.create(ConsentType.SERVICE_TERMS, version, "한국어 약관", true,
                NOW.minusSeconds(1), "https://example.test/ko/" + version, "a".repeat(64), NOW.minusSeconds(2)));
    }

    private void insert(UUID documentId, Instant publishedAt, String locale, String hash, String url) {
        jdbc.update("""
                INSERT INTO consent_document_translations(id,consent_document_id,locale,title,content_url,content_hash,published_at)
                VALUES (UNHEX(REPLACE(?,'-','')),UNHEX(REPLACE(?,'-','')),?,'日本語の文書',?,?,?)
                """, UUID.randomUUID().toString(), documentId.toString(), locale, url, hash, java.time.LocalDateTime.ofInstant(publishedAt, ZoneOffset.UTC));
    }
}
