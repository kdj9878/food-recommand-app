package com.recommendfood.backend.member.internal.domain;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.Immutable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 정책 버전과 별개로 전문 URL·해시를 보존하는 일본어 불변 게시본. */
@Entity
@Immutable
@Table(name = "consent_document_translations")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ConsentDocumentTranslation {
    @Id
    private UUID id;

    @Column(name = "consent_document_id", nullable = false)
    private UUID documentId;

    @Column(nullable = false, length = 8)
    private String locale;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(name = "content_url", nullable = false, length = 500)
    private String contentUrl;

    @Column(name = "content_hash", nullable = false, length = 64)
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.CHAR)
    private String contentHash;

    @Column(name = "published_at", nullable = false)
    private Instant publishedAt;
}
