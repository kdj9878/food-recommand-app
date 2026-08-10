package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.context.TestConfiguration;

import com.recommendfood.backend.member.internal.domain.ConsentDocument;
import com.recommendfood.backend.member.internal.domain.ConsentType;
import com.recommendfood.backend.member.internal.repository.ConsentDocumentRepository;

@DataJpaTest
@Import({ConsentDocumentQueryService.class, ConsentDocumentQueryServiceTest.ClockConfig.class})
class ConsentDocumentQueryServiceTest {

    private static final Instant NOW = Instant.parse("2026-08-06T12:00:00Z");
    private static final String CONTENT_HASH = "a".repeat(64);

    @Autowired
    private ConsentDocumentRepository consentDocumentRepository;

    @Autowired
    private ConsentDocumentQueryService consentDocumentQueryService;

    @DisplayName("문서 유형별로 현재 시행 중인 최신 버전만 반환한다")
    @Test
    void getCurrentDocumentsReturnsLatestEffectiveVersionPerType() {
        saveDocument(ConsentType.SERVICE_TERMS, "terms-v1", NOW.minusSeconds(120));
        saveDocument(ConsentType.SERVICE_TERMS, "terms-v2", NOW.minusSeconds(60));
        saveDocument(ConsentType.PRIVACY_PROCESSING, "privacy-v1", NOW);

        List<ConsentDocument> result = consentDocumentQueryService.getCurrentDocuments();

        assertThat(result)
                .extracting(ConsentDocument::getVersion)
                .containsExactly("terms-v2", "privacy-v1");
    }

    @DisplayName("아직 시행되지 않은 미래 문서는 현재 문서에서 제외한다")
    @Test
    void getCurrentDocumentsExcludesFutureVersion() {
        saveDocument(ConsentType.SERVICE_TERMS, "terms-v1", NOW.minusSeconds(60));
        saveDocument(ConsentType.SERVICE_TERMS, "terms-v2", NOW.plusSeconds(60));

        List<ConsentDocument> result = consentDocumentQueryService.getCurrentDocuments();

        assertThat(result)
                .singleElement()
                .extracting(ConsentDocument::getVersion)
                .isEqualTo("terms-v1");
    }

    @DisplayName("시행 중인 문서가 없으면 빈 목록을 반환한다")
    @Test
    void getCurrentDocumentsReturnsEmptyListWhenNoDocumentIsEffective() {
        saveDocument(ConsentType.SERVICE_TERMS, "terms-v1", NOW.plusSeconds(60));

        assertThat(consentDocumentQueryService.getCurrentDocuments()).isEmpty();
    }

    @DisplayName("시행 시각이 같으면 나중에 생성된 문서를 현재 버전으로 선택한다")
    @Test
    void getCurrentDocumentsUsesCreatedAtAsTieBreaker() {
        saveDocument(
                ConsentType.SERVICE_TERMS,
                "terms-v1",
                NOW.minusSeconds(60),
                NOW.minusSeconds(120)
        );
        saveDocument(
                ConsentType.SERVICE_TERMS,
                "terms-v2",
                NOW.minusSeconds(60),
                NOW.minusSeconds(90)
        );

        assertThat(consentDocumentQueryService.getCurrentDocuments())
                .singleElement()
                .extracting(ConsentDocument::getVersion)
                .isEqualTo("terms-v2");
    }

    /** 지정한 시행 시각보다 60초 먼저 생성된 테스트 문서를 저장한다. */
    private void saveDocument(ConsentType type, String version, Instant effectiveAt) {
        saveDocument(type, version, effectiveAt, effectiveAt.minusSeconds(60));
    }

    /** 지정한 시행·생성 시각을 가진 테스트 문서를 저장한다. */
    private void saveDocument(
            ConsentType type,
            String version,
            Instant effectiveAt,
            Instant createdAt
    ) {
        consentDocumentRepository.saveAndFlush(ConsentDocument.create(
                type,
                version,
                version,
                type == ConsentType.SERVICE_TERMS,
                effectiveAt,
                "https://meochuri.xyz/privacy/" + version,
                CONTENT_HASH,
                createdAt
        ));
    }

    @TestConfiguration
    static class ClockConfig {

        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }
}
