package com.recommendfood.backend.member.internal.records;

import java.time.Instant;
import java.util.UUID;

import com.recommendfood.backend.member.internal.domain.ConsentType;

/**
 * 신규 회원 동의 또는 기존 회원 중요 변경 재동의 화면에 제공하는 개인정보 문서
 *
 * @param id 동의 결정에 사용할 정확한 문서 버전 식별자
 * @param type 문서 유형
 * @param version 문서 버전
 * @param title 화면 표시 제목
 * @param required 필수 문서 여부
 * @param effectiveAt 시행 시각
 * @param contentUrl 전문 HTTPS URL
 */
public record ConsentDocumentResponse(
        UUID id,
        ConsentType type,
        String version,
        String title,
        boolean required,
        Instant effectiveAt,
        String contentUrl
) {
}
