package com.recommendfood.backend.member.internal.api;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.recommendfood.backend.member.internal.application.ConsentDocumentQueryService;
import com.recommendfood.backend.member.internal.domain.ConsentDocument;
import com.recommendfood.backend.member.internal.records.ConsentDocumentResponse;

/**
 * 가입 전에도 접근할 수 있는 개인정보 동의 문서 조회 API다.
 */
@RestController
@RequestMapping("/api/privacy/consent-documents")
class ConsentDocumentController {

    private final ConsentDocumentQueryService consentDocumentQueryService;

    ConsentDocumentController(ConsentDocumentQueryService consentDocumentQueryService) {
        this.consentDocumentQueryService = consentDocumentQueryService;
    }

    /**
     * 현재 시행 중인 개인정보 동의 문서를 유형별로 조회한다.
     *
     * @return 신규 회원의 필수·선택 동의 화면에 표시할 문서 목록
     */
    @GetMapping
    List<ConsentDocumentResponse> currentDocuments() {
        return consentDocumentQueryService.getCurrentDocuments().stream()
                .map(ConsentDocumentController::toResponse)
                .toList();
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
}
