package com.recommendfood.backend.member.internal.api;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestAttribute;
import com.recommendfood.backend.common.localization.ContentLanguageResolver;
import com.recommendfood.common.localization.ContentLanguage;
import com.recommendfood.backend.member.internal.application.ConsentDocumentPresentationService;

import com.recommendfood.backend.common.JwtTokenService;
import com.recommendfood.backend.member.internal.application.RequiredConsentService;
import com.recommendfood.backend.member.internal.domain.ConsentDocument;
import com.recommendfood.backend.member.internal.records.ConsentDocumentResponse;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

/** 기존 회원의 중요 필수 문서 재동의 조회·저장 API */
@RestController
@RequestMapping("/api/me/privacy/required-consents")
class RequiredConsentController {

    private final JwtTokenService jwtTokenService;
    private final RequiredConsentService requiredConsentService;
    private final ConsentDocumentPresentationService presentations;

    RequiredConsentController(
            JwtTokenService jwtTokenService,
            RequiredConsentService requiredConsentService,
            ConsentDocumentPresentationService presentations
    ) {
        this.jwtTokenService = jwtTokenService;
        this.requiredConsentService = requiredConsentService;
        this.presentations = presentations;
    }

    /**
     * 현재 로그인 회원에게 남아 있는 중요 필수 문서 재동의 대상을 조회한다.
     *
     * @param authorization 회원 식별에 사용할 Bearer 인증 헤더
     * @param language 표시 언어
     * @return 재동의가 필요한 현재 필수 문서 목록
     */
    @GetMapping
    List<ConsentDocumentResponse> pendingDocuments(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @RequestAttribute(name = ContentLanguageResolver.REQUEST_ATTRIBUTE, required = false) ContentLanguage language
    ) {
        return requiredConsentService.getPendingRequiredDocuments(
                jwtTokenService.extractMemberId(authorization)
        ).stream().map(document -> language == ContentLanguage.JAPANESE
                ? presentations.present(document, language) : toResponse(document)).toList();
    }

    /**
     * 화면에서 확인한 현재 재동의 대상 전체의 동의 결정을 저장한다.
     *
     * @param authorization 회원 식별에 사용할 Bearer 인증 헤더
     * @param request 동의한 재동의 문서 ID 집합
     * @param language 제시한 문서 언어
     * @return 본문 없는 성공 응답
     */
    @PutMapping
    ResponseEntity<Void> agree(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @Valid @RequestBody RequiredConsentAgreementRequest request,
            @RequestAttribute(name = ContentLanguageResolver.REQUEST_ATTRIBUTE, required = false) ContentLanguage language
    ) {
        var memberId = jwtTokenService.extractMemberId(authorization);
        if (language == ContentLanguage.JAPANESE) {
            requiredConsentService.recordPendingRequiredDecisions(memberId, request.documentIds(), language);
        } else {
            requiredConsentService.recordPendingRequiredDecisions(memberId, request.documentIds());
        }
        return ResponseEntity.noContent().build();
    }

    private static ConsentDocumentResponse toResponse(ConsentDocument document) {
        return new ConsentDocumentResponse(
                document.getId(),
                document.getType(),
                document.getVersion(),
                document.getTitle(),
                document.isRequired(),
                document.getEffectiveAt(),
                document.getContentUrl()
        );
    }

    /**
     * 기존 회원 중요 문서 재동의 요청
     *
     * @param documentIds 화면에서 확인하고 동의한 현재 문서 ID 집합
     */
    record RequiredConsentAgreementRequest(@NotEmpty Set<UUID> documentIds) {
    }
}
