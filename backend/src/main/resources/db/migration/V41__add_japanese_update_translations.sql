-- 한국어 업데이트와 같은 항목에 연결하는 일본어 검수본
CREATE TABLE service_update_translations (
    update_id BIGINT NOT NULL,
    locale VARCHAR(8) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    title VARCHAR(200) NOT NULL,
    PRIMARY KEY (update_id, locale),
    CONSTRAINT fk_update_translation_entry FOREIGN KEY (update_id)
        REFERENCES service_updates (id) ON DELETE CASCADE,
    CONSTRAINT chk_update_translation_locale CHECK (locale = 'ja'),
    CONSTRAINT chk_update_translation_title CHECK (CHAR_LENGTH(TRIM(title)) > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE service_update_translation_changes (
    update_id BIGINT NOT NULL,
    locale VARCHAR(8) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    change_order INT NOT NULL,
    category VARCHAR(20) NOT NULL,
    description VARCHAR(2000) NOT NULL,
    PRIMARY KEY (update_id, locale, change_order),
    CONSTRAINT fk_update_translation_change FOREIGN KEY (update_id, locale)
        REFERENCES service_update_translations (update_id, locale) ON DELETE CASCADE,
    CONSTRAINT chk_update_translation_change_order CHECK (change_order >= 0),
    CONSTRAINT chk_update_translation_category CHECK (category IN ('APP', 'SERVER', 'FOOD')),
    CONSTRAINT chk_update_translation_description CHECK (CHAR_LENGTH(TRIM(description)) > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
