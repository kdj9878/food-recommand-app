-- 한국어 원본·ID·검색 지문은 유지하고 일본어 검수본 저장 구조만 추가
CREATE TABLE food_translations (
    food_id BIGINT NOT NULL,
    locale VARCHAR(8) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    name VARCHAR(100) NOT NULL,
    short_description VARCHAR(300) NOT NULL,
    description TEXT NOT NULL,
    sort_key VARCHAR(200) COLLATE utf8mb4_bin NOT NULL,
    source_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    PRIMARY KEY (food_id, locale),
    CONSTRAINT fk_food_translation_food FOREIGN KEY (food_id) REFERENCES foods (id) ON DELETE CASCADE,
    CONSTRAINT chk_food_translation_locale CHECK (locale = 'ja'),
    CONSTRAINT chk_food_translation_text CHECK (
        CHAR_LENGTH(TRIM(name)) > 0 AND CHAR_LENGTH(TRIM(short_description)) > 0
        AND CHAR_LENGTH(TRIM(description)) > 0 AND CHAR_LENGTH(TRIM(sort_key)) > 0
    ),
    CONSTRAINT chk_food_translation_hash CHECK (REGEXP_LIKE(source_hash, '^[0-9a-f]{64}$', 'c'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE food_search_terms (
    food_id BIGINT NOT NULL,
    locale VARCHAR(8) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    normalized_term VARCHAR(400) COLLATE utf8mb4_bin NOT NULL,
    PRIMARY KEY (locale, normalized_term, food_id),
    KEY idx_food_search_term_food_locale (food_id, locale),
    CONSTRAINT fk_food_search_term_translation FOREIGN KEY (food_id, locale)
        REFERENCES food_translations (food_id, locale) ON DELETE CASCADE,
    CONSTRAINT chk_food_search_term_text CHECK (CHAR_LENGTH(TRIM(normalized_term)) > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE food_cuisine_type_option_translations (
    option_cd VARCHAR(20) NOT NULL,
    locale VARCHAR(8) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    option_name VARCHAR(100) NOT NULL,
    source_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    PRIMARY KEY (option_cd, locale),
    CONSTRAINT fk_cuisine_translation_option FOREIGN KEY (option_cd)
        REFERENCES food_cuisine_type_options (option_cd) ON DELETE CASCADE,
    CONSTRAINT chk_cuisine_translation_locale CHECK (locale = 'ja'),
    CONSTRAINT chk_cuisine_translation_name CHECK (CHAR_LENGTH(TRIM(option_name)) > 0),
    CONSTRAINT chk_cuisine_translation_hash CHECK (REGEXP_LIKE(source_hash, '^[0-9a-f]{64}$', 'c'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE food_category_option_translations (
    option_cd VARCHAR(20) NOT NULL,
    locale VARCHAR(8) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    option_name VARCHAR(100) NOT NULL,
    source_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    PRIMARY KEY (option_cd, locale),
    CONSTRAINT fk_category_translation_option FOREIGN KEY (option_cd)
        REFERENCES food_category_options (option_cd) ON DELETE CASCADE,
    CONSTRAINT chk_category_translation_locale CHECK (locale = 'ja'),
    CONSTRAINT chk_category_translation_name CHECK (CHAR_LENGTH(TRIM(option_name)) > 0),
    CONSTRAINT chk_category_translation_hash CHECK (REGEXP_LIKE(source_hash, '^[0-9a-f]{64}$', 'c'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE food_tag_option_translations (
    option_cd VARCHAR(20) NOT NULL,
    locale VARCHAR(8) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    option_name VARCHAR(100) NOT NULL,
    source_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    PRIMARY KEY (option_cd, locale),
    CONSTRAINT fk_tag_translation_option FOREIGN KEY (option_cd)
        REFERENCES food_tag_options (option_cd) ON DELETE CASCADE,
    CONSTRAINT chk_tag_translation_locale CHECK (locale = 'ja'),
    CONSTRAINT chk_tag_translation_name CHECK (CHAR_LENGTH(TRIM(option_name)) > 0),
    CONSTRAINT chk_tag_translation_hash CHECK (REGEXP_LIKE(source_hash, '^[0-9a-f]{64}$', 'c'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE food_ai_recipe_translations (
    id BIGINT NOT NULL AUTO_INCREMENT,
    food_id BIGINT NOT NULL,
    locale VARCHAR(8) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    summary VARCHAR(500) NOT NULL,
    serving VARCHAR(100) NOT NULL,
    source_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_recipe_translation_food_locale (food_id, locale),
    CONSTRAINT fk_recipe_translation_food FOREIGN KEY (food_id) REFERENCES foods (id) ON DELETE CASCADE,
    CONSTRAINT chk_recipe_translation_locale CHECK (locale = 'ja'),
    CONSTRAINT chk_recipe_translation_text CHECK (CHAR_LENGTH(TRIM(summary)) > 0 AND CHAR_LENGTH(TRIM(serving)) > 0),
    CONSTRAINT chk_recipe_translation_hash CHECK (REGEXP_LIKE(source_hash, '^[0-9a-f]{64}$', 'c'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE food_ai_recipe_translation_ingredients (
    translation_id BIGINT NOT NULL,
    ingredient_order INT NOT NULL,
    ingredient_name VARCHAR(100) NOT NULL,
    amount VARCHAR(100) NOT NULL,
    PRIMARY KEY (translation_id, ingredient_order),
    CONSTRAINT fk_recipe_translation_ingredient FOREIGN KEY (translation_id)
        REFERENCES food_ai_recipe_translations (id) ON DELETE CASCADE,
    CONSTRAINT chk_recipe_translation_ingredient_order CHECK (ingredient_order >= 0),
    CONSTRAINT chk_recipe_translation_ingredient_text CHECK (
        CHAR_LENGTH(TRIM(ingredient_name)) > 0 AND CHAR_LENGTH(TRIM(amount)) > 0
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE food_ai_recipe_translation_steps (
    translation_id BIGINT NOT NULL,
    step_order INT NOT NULL,
    step TEXT NOT NULL,
    PRIMARY KEY (translation_id, step_order),
    CONSTRAINT fk_recipe_translation_step FOREIGN KEY (translation_id)
        REFERENCES food_ai_recipe_translations (id) ON DELETE CASCADE,
    CONSTRAINT chk_recipe_translation_step_order CHECK (step_order >= 0),
    CONSTRAINT chk_recipe_translation_step_text CHECK (CHAR_LENGTH(TRIM(step)) > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 기존 JPA INSERT와 배치 조회는 추가 컬럼을 무시해도 기존 ko 의미를 유지
ALTER TABLE food_search_sessions
    ADD COLUMN query_locale VARCHAR(8) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'ko',
    ADD CONSTRAINT chk_food_search_session_locale CHECK (query_locale IN ('ko', 'ja'));
