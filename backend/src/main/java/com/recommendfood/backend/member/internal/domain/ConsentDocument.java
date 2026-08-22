package com.recommendfood.backend.member.internal.domain;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

import org.hibernate.annotations.UuidGenerator;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 회원에게 제시하는 약관·개인정보 동의 문서의 변경 불가능한 버전이다.
 *
 * <p>같은 유형과 버전은 하나만 저장한다. 게시된 전문은 URL과 SHA-256 해시로 식별하며,
 * 내용이 바뀌면 기존 행을 수정하지 않고 새 버전을 생성한다. 특정 시점의 현재 문서는
 * 시행 시각이 지난 버전 중 가장 최근 문서로 결정한다.</p>
 */
@Entity
@Table(
        name = "consent_documents",
        indexes = @Index(
                name = "idx_consent_document_type_effective",
                columnList = "consent_type, effective_at, id"
        ),
        uniqueConstraints = @UniqueConstraint(
                name = "uk_consent_document_type_version",
                columnNames = {"consent_type", "document_version"}
        )
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ConsentDocument {

    private static final int VERSION_MAX_LENGTH = 50;
    private static final int TITLE_MAX_LENGTH = 100;
    private static final int CONTENT_URL_MAX_LENGTH = 500;
    private static final int SHA_256_HEX_LENGTH = 64;

    /** 문서 버전 식별자 */
    @Id
    @GeneratedValue
    @UuidGenerator
    @Column(nullable = false, updatable = false)
    private UUID id;

    /** 약관 또는 동의 유형 */
    @Enumerated(EnumType.STRING)
    @Column(name = "consent_type", nullable = false, updatable = false, length = 40)
    private ConsentType type;

    /** 유형 안에서 문서 내용을 구분하는 버전 */
    @Column(name = "document_version", nullable = false, updatable = false, length = 50)
    private String version;

    /** 동의 화면에 표시할 문서 제목 */
    @Column(nullable = false, updatable = false, length = 100)
    private String title;

    /** 가입 또는 서비스 이용에 필수인 문서인지 여부 */
    @Column(nullable = false, updatable = false)
    private boolean required;

    /** 기존 회원 확인 이력을 공유하는 정책 버전 */
    @Column(name = "existing_member_confirmation_version", updatable = false, length = 50)
    private String existingMemberConfirmationVersion;

    /** 문서가 효력을 갖기 시작하는 서버 시각 */
    @Column(name = "effective_at", nullable = false, updatable = false)
    private Instant effectiveAt;

    /** 회원이 전문을 확인할 수 있는 HTTPS URL */
    @Column(name = "content_url", nullable = false, updatable = false, length = 500)
    private String contentUrl;

    /** 동의 당시 전문의 동일성을 검증하는 SHA-256 hex 해시 */
    @Column(name = "content_hash", nullable = false, updatable = false, length = 64)
    private String contentHash;

    /** 문서 버전 레코드를 생성한 서버 시각 */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /**
     * 검증된 동의 문서 버전을 생성한다.
     *
     * @param type 문서 유형
     * @param version 문서 버전
     * @param title 화면 표시 제목
     * @param required 필수 문서 여부
     * @param existingMemberConfirmationVersion 기존 회원 확인 이력을 공유하는 정책 버전
     * @param effectiveAt 시행 시각
     * @param contentUrl 전문 HTTPS URL
     * @param contentHash 전문 SHA-256 hex 해시
     * @param createdAt 레코드 생성 시각
     * @return 변경 불가능한 신규 문서 버전
     * @throws NullPointerException 유형 또는 시각 값이 {@code null}인 경우
     * @throws IllegalArgumentException 문자열이 비어 있거나 저장 길이를 초과하거나,
     *         전문 URL·해시 형식이 유효하지 않은 경우
     * @throws NullPointerException 유형 또는 시각 값이 {@code null}인 경우
     * @throws IllegalArgumentException 문자열이 비어 있거나 저장 길이를 초과하거나,
     *         전문 URL·해시 형식이 유효하지 않은 경우
     */
    public static ConsentDocument create(
            ConsentType type,
            String version,
            String title,
            boolean required,
            String existingMemberConfirmationVersion,
            Instant effectiveAt,
            String contentUrl,
            String contentHash,
            Instant createdAt
    ) {
        ConsentDocument document = new ConsentDocument();
        document.type = Objects.requireNonNull(type, "동의 문서 유형은 필수입니다.");
        document.version = requireText(version, "동의 문서 버전", VERSION_MAX_LENGTH);
        document.title = requireText(title, "동의 문서 제목", TITLE_MAX_LENGTH);
        document.required = required;
        if (!required && existingMemberConfirmationVersion != null) {
            throw new IllegalArgumentException("선택 문서는 기존 회원 확인 정책 버전을 지정할 수 없습니다.");
        }
        document.existingMemberConfirmationVersion = required
                ? requireText(
                        existingMemberConfirmationVersion,
                        "기존 회원 확인 정책 버전",
                        VERSION_MAX_LENGTH
                )
                : null;
        document.effectiveAt = Objects.requireNonNull(
                effectiveAt,
                "동의 문서 시행 시각은 필수입니다."
        );
        document.contentUrl = validateContentUrl(contentUrl);
        document.contentHash = validateContentHash(contentHash);
        document.createdAt = Objects.requireNonNull(
                createdAt,
                "동의 문서 생성 시각은 필수입니다."
        );
        return document;
    }

    /**
     * 기존 정책과 호환되는 필수 확인 기본값으로 문서 버전을 생성한다.
     *
     * <p>필수 문서는 기존 회원 확인 대상으로, 선택 문서는 확인 비대상으로 생성한다.</p>
     *
     * @param type 문서 유형
     * @param version 문서 버전
     * @param title 화면 표시 제목
     * @param required 필수 문서 여부
     * @param effectiveAt 시행 시각
     * @param contentUrl 전문 HTTPS URL
     * @param contentHash 전문 SHA-256 hex 해시
     * @param createdAt 레코드 생성 시각
     * @return 변경 불가능한 신규 문서 버전
     */
    public static ConsentDocument create(
            ConsentType type,
            String version,
            String title,
            boolean required,
            Instant effectiveAt,
            String contentUrl,
            String contentHash,
            Instant createdAt
    ) {
        return create(
                type,
                version,
                title,
                required,
                required ? version : null,
                effectiveAt,
                contentUrl,
                contentHash,
                createdAt
        );
    }

    /**
     * 기존 회원에게 새로운 확인 기준을 도입하는 개정인지 확인한다.
     *
     * @return 문서 버전과 확인 정책 버전이 같은 필수 문서이면 {@code true}
     */
    public boolean introducesExistingMemberConfirmation() {
        return required && version.equals(existingMemberConfirmationVersion);
    }

    /**
     * 지정한 시각에 시행된 문서인지 확인한다.
     *
     * @param instant 시행 여부를 판단할 서버 시각
     * @return 시행 시각과 같거나 이후이면 {@code true}
     * @throws NullPointerException 확인 시각이 {@code null}인 경우
     */
    public boolean isEffectiveAt(Instant instant) {
        Objects.requireNonNull(instant, "동의 문서 시행 여부 확인 시각은 필수입니다.");
        return !effectiveAt.isAfter(instant);
    }

    /**
     * 전문 URL 문자열을 정규화하고 HTTPS 형식을 검증한다.
     *
     * @param contentUrl 검증할 전문 URL
     * @return 앞뒤 공백이 제거된 HTTPS URL
     * @throws IllegalArgumentException 값이 비었거나 길이 또는 프로토콜이 유효하지 않은 경우
     */
    private static String validateContentUrl(String contentUrl) {
        String validated = requireText(
                contentUrl,
                "동의 문서 전문 URL",
                CONTENT_URL_MAX_LENGTH
        );
        if (!validated.startsWith("https://")) {
            throw new IllegalArgumentException("동의 문서 전문 URL은 HTTPS여야 합니다.");
        }
        return validated;
    }

    /**
     * 전문 해시를 정규화하고 SHA-256 hex 형식을 검증한다.
     *
     * @param contentHash 검증할 전문 해시
     * @return 소문자로 정규화된 64자리 SHA-256 hex
     * @throws IllegalArgumentException 값이 비었거나 SHA-256 hex 형식이 아닌 경우
     */
    private static String validateContentHash(String contentHash) {
        String validated = requireText(
                contentHash,
                "동의 문서 전문 해시",
                SHA_256_HEX_LENGTH
        ).toLowerCase(Locale.ROOT);
        if (!validated.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException(
                    "동의 문서 전문 해시는 SHA-256 hex 형식이어야 합니다."
            );
        }
        return validated;
    }

    /**
     * 저장할 문자열의 필수 여부와 최대 길이를 검증한다.
     *
     * @param value 검증할 문자열
     * @param field 오류 메시지에 사용할 필드명
     * @param maxLength 허용할 최대 문자 수
     * @return 앞뒤 공백이 제거된 문자열
     * @throws IllegalArgumentException 값이 비었거나 최대 길이를 초과한 경우
     */
    private static String requireText(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + "은(는) 필수입니다.");
        }
        String validated = value.strip();
        if (validated.length() > maxLength) {
            throw new IllegalArgumentException(
                    field + "은(는) " + maxLength + "자를 초과할 수 없습니다."
            );
        }
        return validated;
    }
}
