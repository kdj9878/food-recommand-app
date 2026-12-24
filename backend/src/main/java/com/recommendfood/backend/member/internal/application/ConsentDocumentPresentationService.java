package com.recommendfood.backend.member.internal.application;

import java.net.URI;
import java.time.Clock;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.backend.common.localization.ContentLanguageUnavailableException;
import com.recommendfood.backend.member.internal.domain.ConsentDocument;
import com.recommendfood.backend.member.internal.domain.ConsentDocumentTranslation;
import com.recommendfood.backend.member.internal.records.ConsentDocumentResponse;
import com.recommendfood.backend.member.internal.records.OptionalConsentStatus;
import com.recommendfood.backend.member.internal.repository.ConsentDocumentTranslationRepository;
import com.recommendfood.common.localization.ContentLanguage;

/** 기존 정책·동의 식별자를 유지하며 선택 언어의 불변 전문을 제시하는 서비스. */
@Service
@Transactional(readOnly = true)
public class ConsentDocumentPresentationService {
    private final ConsentDocumentTranslationRepository repository;
    private final Clock clock;

    public ConsentDocumentPresentationService(ConsentDocumentTranslationRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /**
     * 일본어 요청에 사용할 공개 전문을 확인한다.
     * @param document 기존 정책 문서
     * @param language 요청의 표시 언어. null은 한국어 호환 경로
     * @return 일본어 불변 게시본. 한국어는 원본을 사용하므로 null
     * @throws ContentLanguageUnavailableException 일본어 전문이 없거나 URL·해시가 잘못된 경우
     */
    public ConsentDocumentTranslation require(ConsentDocument document, ContentLanguage language) {
        if (language != ContentLanguage.JAPANESE) return null;
        return requireTranslation(document.getId());
    }

    private ConsentDocumentTranslation requireTranslation(java.util.UUID documentId) {
        var translation = repository.findByDocumentIdAndLocaleAndPublishedAtLessThanEqual(documentId, "ja", clock.instant())
                .orElseThrow(ContentLanguageUnavailableException::new);
        try {
            var uri = URI.create(translation.getContentUrl());
            if (!"https".equals(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null
                    || translation.getTitle().isBlank() || !translation.getContentHash().matches("[0-9a-f]{64}")) {
                throw new ContentLanguageUnavailableException();
            }
        } catch (IllegalArgumentException | NullPointerException invalid) {
            throw new ContentLanguageUnavailableException();
        }
        return translation;
    }

    /**
     * 정책 ID·버전·시행 시각을 바꾸지 않고 문서 표시값을 조립한다.
     * @param document 정책 원본
     * @param language 표시 언어
     * @return 선택 언어의 제목·전문 URL을 가진 문서
     * @throws ContentLanguageUnavailableException 일본어 게시본이 준비되지 않은 경우
     */
    public ConsentDocumentResponse present(ConsentDocument document, ContentLanguage language) {
        var translation = require(document, language);
        return new ConsentDocumentResponse(document.getId(), document.getType(), document.getVersion(),
                translation == null ? document.getTitle() : translation.getTitle(), document.isRequired(),
                document.getEffectiveAt(), translation == null ? document.getContentUrl() : translation.getContentUrl());
    }

    /**
     * 이미 제출한 동의 상태는 유지하며 제목과 전문 URL만 선택 언어로 변환한다.
     * @param status 현재 정책에 대한 회원 결정
     * @param language 표시 언어
     * @return 같은 문서 ID·결정·시각을 유지한 선택 동의 상태
     * @throws ContentLanguageUnavailableException 일본어 게시본이 준비되지 않은 경우
     */
    public OptionalConsentStatus present(OptionalConsentStatus status, ContentLanguage language) {
        if (language != ContentLanguage.JAPANESE) return status;
        var translation = requireTranslation(status.documentId());
        return new OptionalConsentStatus(status.documentId(), status.type(), status.version(), translation.getTitle(),
                translation.getContentUrl(), status.effectiveAt(), status.agreed(), status.decidedAt());
    }
}
