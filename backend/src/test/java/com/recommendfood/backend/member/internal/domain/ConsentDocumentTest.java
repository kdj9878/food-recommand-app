package com.recommendfood.backend.member.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ConsentDocumentTest {

    private static final Instant CREATED_AT = Instant.parse("2026-08-06T00:00:00Z");
    private static final Instant EFFECTIVE_AT = Instant.parse("2026-08-07T00:00:00Z");
    private static final String CONTENT_HASH = "A".repeat(64);

    @DisplayName("동의 문서는 문자열을 정규화하고 전문 해시를 소문자로 저장한다")
    @Test
    void createNormalizesDocumentFields() {
        ConsentDocument document = ConsentDocument.create(
                ConsentType.HISTORY_USAGE,
                " privacy-v2 ",
                " 검색·행동 이력 활용 ",
                false,
                EFFECTIVE_AT,
                " https://meochuri.xyz/privacy/history-usage/privacy-v2 ",
                CONTENT_HASH,
                CREATED_AT
        );

        assertThat(document.getType()).isEqualTo(ConsentType.HISTORY_USAGE);
        assertThat(document.getVersion()).isEqualTo("privacy-v2");
        assertThat(document.getTitle()).isEqualTo("검색·행동 이력 활용");
        assertThat(document.isRequired()).isFalse();
        assertThat(document.getExistingMemberConfirmationVersion()).isNull();
        assertThat(document.getEffectiveAt()).isEqualTo(EFFECTIVE_AT);
        assertThat(document.getContentUrl())
                .isEqualTo("https://meochuri.xyz/privacy/history-usage/privacy-v2");
        assertThat(document.getContentHash()).isEqualTo("a".repeat(64));
        assertThat(document.getCreatedAt()).isEqualTo(CREATED_AT);
    }

    @DisplayName("중요하지 않은 필수 문서 개정은 기존 회원 확인 대상에서 제외한다")
    @Test
    void createsNoticeOnlyRequiredDocument() {
        ConsentDocument document = ConsentDocument.create(
                ConsentType.SERVICE_TERMS,
                "terms-v2",
                "서비스 이용약관",
                true,
                "terms-v1",
                EFFECTIVE_AT,
                "https://meochuri.xyz/terms/terms-v2",
                CONTENT_HASH,
                CREATED_AT
        );

        assertThat(document.isRequired()).isTrue();
        assertThat(document.getExistingMemberConfirmationVersion()).isEqualTo("terms-v1");
        assertThat(document.introducesExistingMemberConfirmation()).isFalse();
    }

    @DisplayName("선택 문서는 기존 회원 필수 확인 대상으로 지정할 수 없다")
    @Test
    void rejectsExistingMemberConfirmationForOptionalDocument() {
        assertThatThrownBy(() -> ConsentDocument.create(
                ConsentType.HISTORY_USAGE,
                "history-v2",
                "검색·행동 이력 활용",
                false,
                "history-v2",
                EFFECTIVE_AT,
                "https://meochuri.xyz/privacy/history-v2",
                CONTENT_HASH,
                CREATED_AT
        )).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("선택 문서는 기존 회원 확인 정책 버전을 지정할 수 없습니다.");
    }

    @DisplayName("시행 시각부터 동의 문서를 유효한 문서로 판단한다")
    @Test
    void isEffectiveAtIncludesEffectiveInstant() {
        ConsentDocument document = document(EFFECTIVE_AT);

        assertThat(document.isEffectiveAt(EFFECTIVE_AT.minusNanos(1))).isFalse();
        assertThat(document.isEffectiveAt(EFFECTIVE_AT)).isTrue();
        assertThat(document.isEffectiveAt(EFFECTIVE_AT.plusSeconds(1))).isTrue();
    }

    @DisplayName("동의 문서 생성은 HTTPS 전문 URL과 SHA-256 hex 해시를 요구한다")
    @Test
    void createValidatesContentIdentity() {
        assertThatThrownBy(() -> ConsentDocument.create(
                ConsentType.SERVICE_TERMS,
                "terms-v1",
                "서비스 이용약관",
                true,
                EFFECTIVE_AT,
                "http://meochuri.xyz/terms",
                CONTENT_HASH,
                CREATED_AT
        )).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("동의 문서 전문 URL은 HTTPS여야 합니다.");

        assertThatThrownBy(() -> ConsentDocument.create(
                ConsentType.SERVICE_TERMS,
                "terms-v1",
                "서비스 이용약관",
                true,
                EFFECTIVE_AT,
                "https://meochuri.xyz/terms",
                "invalid-hash",
                CREATED_AT
        )).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("동의 문서 전문 해시는 SHA-256 hex 형식이어야 합니다.");
    }

    @DisplayName("동의 문서 생성은 필수값과 저장 길이를 검증한다")
    @Test
    void createValidatesRequiredValuesAndLengths() {
        assertThatThrownBy(() -> ConsentDocument.create(
                null,
                "terms-v1",
                "서비스 이용약관",
                true,
                EFFECTIVE_AT,
                "https://meochuri.xyz/terms",
                CONTENT_HASH,
                CREATED_AT
        )).isInstanceOf(NullPointerException.class)
                .hasMessage("동의 문서 유형은 필수입니다.");

        assertThatThrownBy(() -> ConsentDocument.create(
                ConsentType.SERVICE_TERMS,
                "v".repeat(51),
                "서비스 이용약관",
                true,
                EFFECTIVE_AT,
                "https://meochuri.xyz/terms",
                CONTENT_HASH,
                CREATED_AT
        )).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("동의 문서 버전은(는) 50자를 초과할 수 없습니다.");
    }

    @DisplayName("동의 문서 생성은 비어 있는 버전과 제목과 전문 정보를 거부한다")
    @Test
    void createRejectsBlankTextFields() {
        assertThatThrownBy(() -> create(" ", "서비스 이용약관", validUrl(), CONTENT_HASH))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("동의 문서 버전은(는) 필수입니다.");
        assertThatThrownBy(() -> create("terms-v1", " ", validUrl(), CONTENT_HASH))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("동의 문서 제목은(는) 필수입니다.");
        assertThatThrownBy(() -> create("terms-v1", "서비스 이용약관", " ", CONTENT_HASH))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("동의 문서 전문 URL은(는) 필수입니다.");
        assertThatThrownBy(() -> create("terms-v1", "서비스 이용약관", validUrl(), " "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("동의 문서 전문 해시은(는) 필수입니다.");
    }

    @DisplayName("동의 문서 생성은 제목과 전문 URL과 해시의 저장 길이를 검증한다")
    @Test
    void createRejectsTextFieldsOverStorageLength() {
        assertThatThrownBy(() -> create(
                "terms-v1",
                "가".repeat(101),
                validUrl(),
                CONTENT_HASH
        )).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("동의 문서 제목은(는) 100자를 초과할 수 없습니다.");
        assertThatThrownBy(() -> create(
                "terms-v1",
                "서비스 이용약관",
                "https://meochuri.xyz/" + "a".repeat(480),
                CONTENT_HASH
        )).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("동의 문서 전문 URL은(는) 500자를 초과할 수 없습니다.");
        assertThatThrownBy(() -> create(
                "terms-v1",
                "서비스 이용약관",
                validUrl(),
                "a".repeat(65)
        )).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("동의 문서 전문 해시은(는) 64자를 초과할 수 없습니다.");
    }

    @DisplayName("동의 문서는 시행 시각과 생성 시각을 반드시 요구한다")
    @Test
    void createRequiresServerTimestamps() {
        assertThatThrownBy(() -> ConsentDocument.create(
                ConsentType.SERVICE_TERMS,
                "terms-v1",
                "서비스 이용약관",
                true,
                null,
                validUrl(),
                CONTENT_HASH,
                CREATED_AT
        )).isInstanceOf(NullPointerException.class)
                .hasMessage("동의 문서 시행 시각은 필수입니다.");
        assertThatThrownBy(() -> ConsentDocument.create(
                ConsentType.SERVICE_TERMS,
                "terms-v1",
                "서비스 이용약관",
                true,
                EFFECTIVE_AT,
                validUrl(),
                CONTENT_HASH,
                null
        )).isInstanceOf(NullPointerException.class)
                .hasMessage("동의 문서 생성 시각은 필수입니다.");
    }

    @DisplayName("동의 문서 시행 여부 확인은 기준 시각을 반드시 요구한다")
    @Test
    void isEffectiveAtRequiresReferenceTime() {
        assertThatThrownBy(() -> document(EFFECTIVE_AT).isEffectiveAt(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("동의 문서 시행 여부 확인 시각은 필수입니다.");
    }

    private ConsentDocument create(
            String version,
            String title,
            String contentUrl,
            String contentHash
    ) {
        return ConsentDocument.create(
                ConsentType.SERVICE_TERMS,
                version,
                title,
                true,
                EFFECTIVE_AT,
                contentUrl,
                contentHash,
                CREATED_AT
        );
    }

    private String validUrl() {
        return "https://meochuri.xyz/terms/terms-v1";
    }

    private ConsentDocument document(Instant effectiveAt) {
        return ConsentDocument.create(
                ConsentType.SERVICE_TERMS,
                "terms-v1",
                "서비스 이용약관",
                true,
                effectiveAt,
                validUrl(),
                CONTENT_HASH,
                CREATED_AT
        );
    }
}
