package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;
import com.recommendfood.backend.common.localization.ContentLanguageUnavailableException;
import com.recommendfood.backend.member.internal.domain.ConsentDocument;
import com.recommendfood.backend.member.internal.domain.ConsentType;
import com.recommendfood.backend.member.internal.records.OptionalConsentStatus;
import com.recommendfood.backend.member.internal.repository.ConsentDocumentTranslationRepository;
import com.recommendfood.backend.support.ConsentTranslationFixture;
import com.recommendfood.common.localization.ContentLanguage;

class ConsentDocumentPresentationServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-13T00:00:00Z");
    private final ConsentDocumentTranslationRepository repository = mock(ConsentDocumentTranslationRepository.class);
    private final ConsentDocumentPresentationService service = new ConsentDocumentPresentationService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
    private final ConsentDocument document = document();

    @Test
    void preservesKoreanContractWithoutTranslationLookup() {
        var response = service.present(document, ContentLanguage.KOREAN);
        assertThat(response.title()).isEqualTo(document.getTitle());
        assertThat(response.contentUrl()).isEqualTo(document.getContentUrl());
        assertThat(service.require(document, null)).isNull();
        var status = status();
        assertThat(service.present(status, ContentLanguage.KOREAN)).isSameAs(status);
        verifyNoInteractions(repository);
    }

    @Test
    void japanesePresentationKeepsPolicyAndPreviouslySubmittedDecision() {
        var translation = ConsentTranslationFixture.japanese(document, NOW);
        when(repository.findByDocumentIdAndLocaleAndPublishedAtLessThanEqual(document.getId(), "ja", NOW)).thenReturn(Optional.of(translation));
        var response = service.present(document, ContentLanguage.JAPANESE);
        assertThat(response.id()).isEqualTo(document.getId());
        assertThat(response.version()).isEqualTo(document.getVersion());
        assertThat(response.title()).isEqualTo("日本語の文書");
        assertThat(response.contentUrl()).isEqualTo(translation.getContentUrl());
        var result = service.present(status(), ContentLanguage.JAPANESE);
        assertThat(result.agreed()).isTrue();
        assertThat(result.decidedAt()).isEqualTo(NOW);
        assertThat(result.documentId()).isEqualTo(document.getId());
        assertThat(result.title()).isEqualTo(translation.getTitle());
    }

    @Test
    void missingJapaneseTextIsNeverReplacedWithKorean() {
        assertThatThrownBy(() -> service.present(document, ContentLanguage.JAPANESE)).isInstanceOf(ContentLanguageUnavailableException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"contentUrl", "contentHash", "title", "malformedUrl", "userinfoUrl", "missingHost", "nullUrl"})
    void rejectsDamagedPresentationBeforeUsingIt(String field) {
        var translation = ConsentTranslationFixture.japanese(document, NOW);
        switch (field) {
            case "malformedUrl" -> ReflectionTestUtils.setField(translation, "contentUrl", "https://bad host");
            case "userinfoUrl" -> ReflectionTestUtils.setField(translation, "contentUrl", "https://user@example.test/legal");
            case "missingHost" -> ReflectionTestUtils.setField(translation, "contentUrl", "https:/legal");
            case "nullUrl" -> ReflectionTestUtils.setField(translation, "contentUrl", null);
            default -> ReflectionTestUtils.setField(translation, field, field.equals("title") ? " " : "invalid");
        }
        when(repository.findByDocumentIdAndLocaleAndPublishedAtLessThanEqual(document.getId(), "ja", NOW)).thenReturn(Optional.of(translation));
        assertThatThrownBy(() -> service.require(document, ContentLanguage.JAPANESE)).isInstanceOf(ContentLanguageUnavailableException.class);
    }

    private OptionalConsentStatus status() {
        return new OptionalConsentStatus(document.getId(), document.getType(), document.getVersion(), document.getTitle(), document.getContentUrl(), document.getEffectiveAt(), true, NOW);
    }

    private static ConsentDocument document() {
        var document = ConsentDocument.create(ConsentType.SERVICE_TERMS, "v1", "한국어 약관", true, NOW, "https://example.test/legal/ko/v1", "a".repeat(64), NOW);
        ReflectionTestUtils.setField(document, "id", UUID.randomUUID());
        return document;
    }
}
