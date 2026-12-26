package com.recommendfood.backend.member.internal.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import org.hibernate.annotations.UuidGenerator;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 회원이 특정 문서 버전에 대해 내린 결정을 변경 없이 보존하는 감사 이력이다.
 *
 * <p>확인, 동의, 거부, 철회와 재동의마다 새 행을 생성한다. 기존 행을 수정하지 않으므로 한 회원의
 * 결정 상태는 유형별 문서와 결정 시각을 기준으로 가장 최근 이력을 조회해 판단한다.</p>
 */
@Entity
@Table(
        name = "member_consents",
        indexes = {
                @Index(
                        name = "idx_member_consent_member_decided",
                        columnList = "member_id, decided_at, id"
                ),
                @Index(
                        name = "idx_member_consent_document_decided",
                        columnList = "consent_document_id, decided_at, id"
                )
        }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MemberConsent {

    /** 동의 결정 이력 식별자 */
    @Id
    @GeneratedValue
    @UuidGenerator
    @Column(nullable = false, updatable = false)
    private UUID id;

    /** 결정을 내린 회원 */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false, updatable = false)
    private MemberProfile member;

    /** 회원에게 제시된 정확한 문서 버전 */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "consent_document_id", nullable = false, updatable = false)
    private ConsentDocument document;

    /** 회원이 명시한 확인·동의 또는 거부 결정 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private MemberConsentDecision decision;

    /** 결정을 서버가 기록한 시각 */
    @Column(name = "decided_at", nullable = false, updatable = false)
    private Instant decidedAt;

    /** 제시한 문서의 언어. 기존 이력과 한국어 요청은 ko */
    @Column(name = "presentation_locale", nullable = false, updatable = false, length = 8)
    private String presentationLocale = "ko";

    /** 일본어 동의 시 URL·해시를 재현할 불변 게시본. 한국어는 원본 문서 참조 */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "document_translation_id", updatable = false)
    private ConsentDocumentTranslation translation;

    /**
     * 같은 정책의 일본어 전문을 제시한 결정 이력을 생성한다.
     *
     * <p>번역본이 null이면 한국어 원문을 제시한 이력이다. 번역본은 같은 정책의 일본어 게시본이며
     * 결정 시각까지 공개되어 있어야 한다. 원본 문서의 시행 시각 검증도 동일하게 적용한다.</p>
     *
     * @param member 결정을 내린 회원
     * @param document 기존 정책 버전
     * @param decision 동의 또는 거부 결정
     * @param decidedAt 서버 결정 시각
     * @param translation 공개 일본어 게시본. 한국어는 null
     * @return 정책 동의와 제시 언어를 함께 보존할 이력
     * @throws NullPointerException 회원, 문서, 결정 또는 결정 시각이 null인 경우
     * @throws IllegalArgumentException 문서 시행 전의 결정이거나 다른 정책·일본어가 아닌 언어·미래 공개 번역본을 연결한 경우
     * @see #record(MemberProfile, ConsentDocument, MemberConsentDecision, Instant)
     */
    public static MemberConsent record(MemberProfile member, ConsentDocument document, MemberConsentDecision decision,
                                       Instant decidedAt, ConsentDocumentTranslation translation) {
        var consent = record(member, document, decision, decidedAt);
        if (translation != null) {
            if (!document.getId().equals(translation.getDocumentId()) || !"ja".equals(translation.getLocale())
                    || translation.getPublishedAt().isAfter(decidedAt)) {
                throw new IllegalArgumentException("동의 문서와 일본어 게시본이 일치하지 않습니다.");
            }
            consent.presentationLocale = "ja";
            consent.translation = translation;
        }
        return consent;
    }

    /**
     * 회원의 문서 확인·동의 결정을 append-only 이력으로 생성한다.
     *
     * @param member 결정을 내린 회원
     * @param document 회원에게 제시한 문서 버전
     * @param decision 확인·동의 또는 거부 결정
     * @param decidedAt 서버가 기록한 결정 시각
     * @return 변경 불가능한 회원 문서 결정 이력
     * @throws NullPointerException 회원, 문서, 결정 또는 결정 시각이 {@code null}인 경우
     * @throws IllegalArgumentException 문서 시행 시각 전에 내린 결정인 경우
     */
    public static MemberConsent record(
            MemberProfile member,
            ConsentDocument document,
            MemberConsentDecision decision,
            Instant decidedAt
    ) {
        MemberConsent consent = new MemberConsent();
        consent.member = Objects.requireNonNull(member, "동의 회원은 필수입니다.");
        consent.document = Objects.requireNonNull(document, "동의 문서는 필수입니다.");
        consent.decision = Objects.requireNonNull(decision, "동의 결정은 필수입니다.");
        consent.decidedAt = Objects.requireNonNull(
                decidedAt,
                "동의 결정 시각은 필수입니다."
        );
        if (!document.isEffectiveAt(decidedAt)) {
            throw new IllegalArgumentException("시행 전 동의 문서에는 결정할 수 없습니다.");
        }
        return consent;
    }
}
