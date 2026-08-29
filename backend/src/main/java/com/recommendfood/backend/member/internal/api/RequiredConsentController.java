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

    RequiredConsentController(
            JwtTokenService jwtTokenService,
            RequiredConsentService requiredConsentService
    ) {
        this.jwtTokenService = jwtTokenService;
        this.requiredConsentService = requiredConsentService;
    }

    /**
     * 현재 로그인 회원에게 남아 있는 중요 필수 문서 재동의 대상을 조회한다.
     *
     * @param authorization 회원 식별에 사용할 Bearer 인증 헤더
     * @return 재동의가 필요한 현재 필수 문서 목록
     */
    @GetMapping
    List<ConsentDocumentResponse> pendingDocuments(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization
    ) {
        return requiredConsentService.getPendingRequiredDocuments(
                jwtTokenService.extractMemberId(authorization)
        ).stream().map(RequiredConsentController::toResponse).toList();
    }

    /**
     * 화면에서 확인한 현재 재동의 대상 전체의 동의 결정을 저장한다.
     *
     * @param authorization 회원 식별에 사용할 Bearer 인증 헤더
     * @param request 동의한 재동의 문서 ID 집합
     * @return 본문 없는 성공 응답
     */
    @PutMapping
    ResponseEntity<Void> agree(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @Valid @RequestBody RequiredConsentAgreementRequest request
    ) {
        requiredConsentService.recordPendingRequiredDecisions(
                jwtTokenService.extractMemberId(authorization),
                request.documentIds()
        );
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
