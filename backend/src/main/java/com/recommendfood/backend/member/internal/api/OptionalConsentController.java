package com.recommendfood.backend.member.internal.api;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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
import com.recommendfood.backend.member.internal.application.OptionalConsentService;
import com.recommendfood.backend.member.internal.records.OptionalConsentStatus;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** 로그인 회원의 현재 개인정보 선택 동의 조회·변경 API */
@RestController
@RequestMapping("/api/me/privacy/optional-consents")
class OptionalConsentController {

    private final JwtTokenService jwtTokenService;
    private final OptionalConsentService optionalConsentService;
    private final ConsentDocumentPresentationService presentations;

    OptionalConsentController(
            JwtTokenService jwtTokenService,
            OptionalConsentService optionalConsentService,
            ConsentDocumentPresentationService presentations
    ) {
        this.jwtTokenService = jwtTokenService;
        this.optionalConsentService = optionalConsentService;
        this.presentations = presentations;
    }

    /**
     * 현재 시행 중인 선택 동의 문서와 회원의 상태를 조회한다.
     *
     * @param authorization 회원 식별에 사용할 Bearer 인증 헤더
     * @param language 표시 언어
     * @return 현재 선택 동의 상태 목록
     */
    @GetMapping
    List<OptionalConsentStatus> currentStatuses(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @RequestAttribute(name = ContentLanguageResolver.REQUEST_ATTRIBUTE, required = false) ContentLanguage language
    ) {
        var statuses = optionalConsentService.getCurrentStatuses(
                jwtTokenService.extractMemberId(authorization)
        );
        return language == ContentLanguage.JAPANESE
                ? statuses.stream().map(status -> presentations.present(status, language)).toList() : statuses;
    }

    /**
     * 현재 선택 동의 문서에 대한 동의 또는 거부 결정을 기록한다.
     *
     * @param authorization 회원 식별에 사용할 Bearer 인증 헤더
     * @param documentId 현재 선택 동의 문서 ID
     * @param request 변경할 동의 여부
     * @param language 제시한 문서 언어
     * @return 변경 후 선택 동의 상태
     */
    @PutMapping("/{documentId}")
    OptionalConsentStatus update(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @PathVariable UUID documentId,
            @Valid @RequestBody UpdateOptionalConsentRequest request,
            @RequestAttribute(name = ContentLanguageResolver.REQUEST_ATTRIBUTE, required = false) ContentLanguage language
    ) {
        var memberId = jwtTokenService.extractMemberId(authorization);
        return language == ContentLanguage.JAPANESE
                ? optionalConsentService.update(memberId, documentId, request.agreed(), language)
                : optionalConsentService.update(memberId, documentId, request.agreed());
    }

    /**
     * 개인정보 선택 동의 변경 요청
     *
     * @param agreed 동의하면 {@code true}, 거부 또는 철회하면 {@code false}
     */
    record UpdateOptionalConsentRequest(@NotNull Boolean agreed) {
    }
}
