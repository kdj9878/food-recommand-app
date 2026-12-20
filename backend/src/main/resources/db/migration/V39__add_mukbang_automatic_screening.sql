-- 과거 none 검색 이력에서 strict 통과 근거를 추정하지 않음
ALTER TABLE mukbang_videos
    ADD COLUMN screening_status VARCHAR(20) NOT NULL DEFAULT 'HOLD',
    ADD COLUMN strict_search_matched_at DATETIME(6) NULL,
    ADD COLUMN strict_search_query VARCHAR(200) NULL,
    ADD CONSTRAINT chk_mukbang_screening_status CHECK (BINARY screening_status IN ('HOLD', 'PASS')),
    ADD CONSTRAINT chk_mukbang_screening_pass CHECK (
        BINARY screening_status <> 'PASS' OR (
            BINARY youtube_age_restriction = 'NOT_RESTRICTED'
            AND safety_checked_at IS NOT NULL AND strict_search_matched_at IS NOT NULL
            AND strict_search_query IS NOT NULL AND CHAR_LENGTH(TRIM(strict_search_query)) > 0)),
    DROP INDEX idx_mukbang_video_food_uploaded,
    DROP INDEX idx_mukbang_video_food_likes,
    DROP INDEX idx_mukbang_video_food_views,
    ADD INDEX idx_mukbang_video_food_uploaded (food_id, youtube_age_restriction, uploaded_at, id),
    ADD INDEX idx_mukbang_video_food_likes (food_id, youtube_age_restriction, likes, id),
    ADD INDEX idx_mukbang_video_food_views (food_id, youtube_age_restriction, views, id);
