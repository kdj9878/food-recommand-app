package com.recommendfood.backend.member.internal.records;

import java.time.Instant;
import java.util.UUID;

import com.recommendfood.backend.member.internal.domain.ConsentType;

/**
 * 현재 선택 동의 문서와 회원의 결정 상태
 *
 * @param documentId 현재 문서 식별자
 * @param type 동의 문서 유형
 * @param version 현재 문서 버전
 * @param title 화면 표시 제목
 * @param contentUrl 전문 URL
 * @param effectiveAt 현재 문서 시행 시각
 * @param agreed 현재 문서에 동의했는지 여부
 * @param decidedAt 현재 문서에 마지막 결정을 내린 시각. 결정 전이면 {@code null}
 */
public record OptionalConsentStatus(
        UUID documentId,
        ConsentType type,
        String version,
        String title,
        String contentUrl,
        Instant effectiveAt,
        boolean agreed,
        Instant decidedAt
) {
}
