-- 같은 정책 버전의 일본어 불변 번역본. 실제 전문 검수·게시 전에는 적재하지 않음
CREATE TABLE consent_document_translations (
    id BINARY(16) NOT NULL,
    consent_document_id BINARY(16) NOT NULL,
    locale VARCHAR(8) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    title VARCHAR(100) NOT NULL,
    content_url VARCHAR(500) NOT NULL,
    content_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    published_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_consent_translation_document_locale (consent_document_id, locale),
    UNIQUE KEY uk_consent_translation_document_id (consent_document_id, id),
    CONSTRAINT fk_consent_translation_document FOREIGN KEY (consent_document_id) REFERENCES consent_documents (id),
    CONSTRAINT chk_consent_translation_locale CHECK (locale = 'ja'),
    CONSTRAINT chk_consent_translation_title CHECK (CHAR_LENGTH(TRIM(title)) > 0),
    CONSTRAINT chk_consent_translation_url CHECK (content_url LIKE 'https://%'),
    CONSTRAINT chk_consent_translation_hash CHECK (REGEXP_LIKE(content_hash, '^[0-9a-f]{64}$', 'c'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

ALTER TABLE member_consents
    ADD COLUMN document_translation_id BINARY(16) NULL,
    ADD COLUMN presentation_locale VARCHAR(8) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'ko',
    ADD KEY idx_member_consent_translation (consent_document_id, document_translation_id),
    ADD CONSTRAINT fk_member_consent_translation FOREIGN KEY (consent_document_id, document_translation_id)
        REFERENCES consent_document_translations (consent_document_id, id),
    ADD CONSTRAINT chk_member_consent_presentation CHECK (
        (presentation_locale = 'ko' AND document_translation_id IS NULL)
        OR (presentation_locale = 'ja' AND document_translation_id IS NOT NULL)
    );
