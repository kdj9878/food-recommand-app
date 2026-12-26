package com.recommendfood.backend.member.internal.api;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import com.recommendfood.backend.common.JwtTokenService;
import com.recommendfood.backend.common.localization.ContentLanguageUnavailableException;
import com.recommendfood.backend.member.internal.application.*;
import com.recommendfood.backend.member.internal.domain.*;
import com.recommendfood.backend.member.internal.records.OptionalConsentStatus;
import com.recommendfood.backend.member.internal.repository.ConsentDocumentTranslationRepository;
import com.recommendfood.backend.support.ConsentTranslationFixture;
import com.recommendfood.common.localization.ContentLanguage;

@WebMvcTest({ConsentDocumentController.class, RequiredConsentController.class, OptionalConsentController.class})
@Import(ConsentDocumentPresentationService.class)
class JapaneseConsentControllerTest {
    private static final Instant NOW = Instant.parse("2026-12-13T00:00:00Z");
    private static final UUID MEMBER_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID DOCUMENT_ID = UUID.fromString("22222222-2222-4222-8222-222222222222");
    @Autowired MockMvc mvc;
    @MockitoBean ConsentDocumentQueryService documents;
    @MockitoBean RequiredConsentService required;
    @MockitoBean OptionalConsentService optional;
    @MockitoBean ConsentDocumentTranslationRepository translations;
    @MockitoBean JwtTokenService tokens;
    @MockitoBean Clock clock;
    private ConsentDocument document;

    @BeforeEach
    void setup() {
        when(clock.instant()).thenReturn(NOW);
        when(tokens.extractMemberId("Bearer token")).thenReturn(MEMBER_ID);
        document = ConsentDocument.create(ConsentType.SERVICE_TERMS, "v1", "한국어 약관", true, NOW,
                "https://example.test/ko/v1", "a".repeat(64), NOW);
        ReflectionTestUtils.setField(document, "id", DOCUMENT_ID);
        when(documents.getCurrentDocuments()).thenReturn(List.of(document));
    }

    @Test
    void missingJapaneseDocumentUsesUncached503InsteadOfKoreanFallback() throws Exception {
        mvc.perform(get("/api/privacy/consent-documents").header("Accept-Language", "ja"))
                .andExpect(status().isServiceUnavailable()).andExpect(header().string("Content-Language", "ja"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.message").value("日本語でのサービスは現在準備中です。しばらくしてからもう一度お試しください。"));
    }

    @Test
    void publishedJapaneseDocumentKeepsPolicyIdAndReconsentSelection() throws Exception {
        when(translations.findByDocumentIdAndLocaleAndPublishedAtLessThanEqual(DOCUMENT_ID, "ja", NOW))
                .thenReturn(Optional.of(ConsentTranslationFixture.japanese(document, NOW)));
        when(required.getPendingRequiredDocuments(MEMBER_ID)).thenReturn(List.of(document));
        for (var path : List.of("/api/privacy/consent-documents", "/api/me/privacy/required-consents")) {
            mvc.perform(get(path).header("Accept-Language", "ja-JP").header("Authorization", "Bearer token"))
                    .andExpect(status().isOk()).andExpect(header().string("Content-Language", "ja"))
                    .andExpect(jsonPath("$[0].id").value(DOCUMENT_ID.toString()))
                    .andExpect(jsonPath("$[0].version").value("v1"))
                    .andExpect(jsonPath("$[0].title").value("日本語の文書"))
                    .andExpect(jsonPath("$[0].contentUrl").value("https://example.test/legal/ja/v1"));
        }
    }

    @Test
    void optionalReadKeepsSubmittedDecisionWhileTranslatingDisplay() throws Exception {
        when(translations.findByDocumentIdAndLocaleAndPublishedAtLessThanEqual(DOCUMENT_ID, "ja", NOW))
                .thenReturn(Optional.of(ConsentTranslationFixture.japanese(document, NOW)));
        when(optional.getCurrentStatuses(MEMBER_ID)).thenReturn(List.of(new OptionalConsentStatus(DOCUMENT_ID,
                ConsentType.GOOGLE_PROFILE, "v1", "한국어 동의", "https://example.test/ko/v1", NOW, true, NOW)));
        mvc.perform(get("/api/me/privacy/optional-consents").header("Accept-Language", "ja").header("Authorization", "Bearer token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].title").value("日本語の文書"))
                .andExpect(jsonPath("$[0].agreed").value(true)).andExpect(jsonPath("$[0].decidedAt").value(NOW.toString()));
    }

    @Test
    void writesForwardPresentationLanguageToTransactionalServices() throws Exception {
        mvc.perform(put("/api/me/privacy/required-consents").header("Accept-Language", "ja").header("Authorization", "Bearer token")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"documentIds\":[\"" + DOCUMENT_ID + "\"]}"))
                .andExpect(status().isNoContent());
        verify(required).recordPendingRequiredDecisions(MEMBER_ID, Set.of(DOCUMENT_ID), ContentLanguage.JAPANESE);
        when(optional.update(MEMBER_ID, DOCUMENT_ID, true, ContentLanguage.JAPANESE)).thenThrow(new ContentLanguageUnavailableException());
        mvc.perform(put("/api/me/privacy/optional-consents/" + DOCUMENT_ID).header("Accept-Language", "ja").header("Authorization", "Bearer token")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"agreed\":true}"))
                .andExpect(status().isServiceUnavailable());
        verify(optional, never()).update(MEMBER_ID, DOCUMENT_ID, true);
    }
}
